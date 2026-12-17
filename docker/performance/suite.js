import http from 'k6/http';
import { check, sleep } from 'k6';
import exec from 'k6/execution';
import { Counter } from 'k6/metrics';

// Solo se permite el DNS interno del proyecto de laboratorio.
const BASE = 'http://frontend/api/v1';
const VUS = Number(__ENV.PERF_VUS || '100');
const STOCK = Number(__ENV.PERF_STOCK || '25');
const SMALL = Math.min(VUS, 20);
const MARKET = Math.min(VUS, 50);
const PASSWORD = __ENV.PERF_FIXTURE_PASSWORD;
const okAforo = new Counter('aforo_compras');
const rejectedAforo = new Counter('aforo_sin_plazas');
const okDistributed = new Counter('distribuidas_compras');
const okIdem = new Counter('idempotencia_respuestas');
const okResale = new Counter('reventa_compras');
const rejectedResale = new Counter('reventa_sin_oferta');
const okValidation = new Counter('qr_validaciones');
const rejectedValidation = new Counter('qr_ya_utilizado');
const okTransfer = new Counter('transferencias_aceptadas');
const rejectedTransfer = new Counter('transferencias_sin_titularidad');

function wave(name, vus, start, duration = '50s') {
    return { executor: 'per-vu-iterations', exec: name, vus, iterations: 1,
        startTime: start, maxDuration: duration, gracefulStop: '0s' };
}
export const options = {
    setupTimeout: '10m', teardownTimeout: '1m',
    scenarios: {
        catalogo: { executor: 'constant-vus', exec: 'catalogo', vus: SMALL, duration: '25s', gracefulStop: '5s' },
        aforo: wave('aforo', VUS, '30s'),
        distribuidas: wave('distribuidas', VUS, '85s'),
        idempotencia: wave('idempotencia', SMALL, '140s', '30s'),
        reventa: wave('reventa', MARKET, '175s', '30s'),
        validacion: wave('validacion', SMALL, '210s', '30s'),
        transferencia: wave('transferencia', SMALL, '245s', '30s'),
    },
    thresholds: {
        checks: ['rate==1'], http_req_failed: ['rate==0'],
        aforo_compras: [`count==${STOCK}`], aforo_sin_plazas: [`count==${VUS - STOCK}`],
        distribuidas_compras: [`count==${VUS}`], idempotencia_respuestas: [`count==${SMALL}`],
        reventa_compras: ['count==1'], reventa_sin_oferta: [`count==${MARKET - 1}`],
        qr_validaciones: ['count==1'], qr_ya_utilizado: [`count==${SMALL - 1}`],
        transferencias_aceptadas: ['count==1'], transferencias_sin_titularidad: [`count==${SMALL - 1}`],
    },
};
function email(alias) { return `perf.${alias}@ticketflow.test`; }
function buyer(i) { return email(`comprador${String(i+1).padStart(3,'0')}`); }
function uuid(i) { return `00000000-0000-4000-8000-${String(i+1).padStart(12,'0')}`; }
function params(token, name, statuses = [200]) {
    const headers = { 'Content-Type': 'application/json' };
    if (token) headers.Authorization = `Bearer ${token}`;
    return { headers, tags: { name }, responseCallback: http.expectedStatuses(...statuses), timeout: '30s' };
}
function get(path, token, name) { return http.get(BASE + path, params(token, name)); }
function post(path, body, token, name, statuses) { return http.post(BASE + path, JSON.stringify(body), params(token, name, statuses)); }
function json(res) { try { return res.json(); } catch (_) { return null; } }
function must(res, status, step) {
    if (res.status !== status) throw new Error(`${step}: HTTP ${res.status} (esperado ${status})`);
    const result = json(res);
    if (result === null) throw new Error(`${step}: respuesta JSON invalida`);
    return result;
}
function login(address) {
    const response = must(post('/auth/login', {email:address,password:PASSWORD}, null, 'login_preparacion', [200]), 200, 'login fixture');
    if (!response.accessToken) throw new Error('No se recibio token');
    return response.accessToken;
}
function reserve(ev, token, key, statuses=[201]) {
    return post('/reservas',{eventoId:ev.id,tipoEntradaId:ev.type,cantidad:1,claveIdempotencia:key}, token,'crear_reserva',statuses);
}
function buy(id, token) { return post('/compras',{reservaId:id},token,'confirmar_compra',[201]); }
function seedEntry(ev, token, key) {
    const r = must(reserve(ev,token,key),201,'reserva fixture');
    const c = must(buy(r.id,token),201,'compra fixture');
    if (!c.entradas || c.entradas.length !== 1) throw new Error('Fixture no emitio exactamente una entrada');
    return c.entradas[0].id;
}
export function setup() {
    if (!Number.isInteger(VUS) || VUS < 2 || VUS > 500 || !Number.isInteger(STOCK) || STOCK < 1 || STOCK >= VUS || !PASSWORD) throw new Error('Configuracion experimental invalida');
    const events = must(get('/eventos',null,'catalogo_preparacion'),200,'catalogo fixture');
    if (!Array.isArray(events) || events.length !== 9 || events.some(e=>!e.titulo.startsWith('PERF-'))) throw new Error('Catalogo no corresponde exclusivamente al laboratorio');
    function find(title) {
        const e = events.find(x=>x.titulo===title);
        if (!e) throw new Error(`Falta fixture ${title}`);
        const types = must(get(`/eventos/${e.id}/tipos-entrada`,null,'tipos_preparacion'),200,'tipos fixture');
        if (!Array.isArray(types) || types.length !== 1) throw new Error(`Tipo invalido: ${title}`);
        return {id:e.id,type:types[0].id};
    }
    const aforoEvent=find('PERF-AFORO');
    const dist=[1,2,3,4].map(i=>find(`PERF-DISTRIBUIDO-${i}`));
    const idem=find('PERF-IDEMPOTENCIA'), resale=find('PERF-REVENTA'), validation=find('PERF-VALIDACION'), transfer=find('PERF-TRANSFERENCIA');
    // Autenticacion real previa; lotes acotados para no confundir login BCrypt con las compras.
    const tokens=[];
    for (let start=0;start<VUS;start+=8) {
        const requests=[];
        for (let i=start;i<Math.min(start+8,VUS);i++) requests.push({method:'POST',url:BASE+'/auth/login',body:JSON.stringify({email:buyer(i),password:PASSWORD}),params:params(null,'login_preparacion',[200])});
        for (const response of http.batch(requests)) {
            const item=must(response,200,'login comprador');
            if (!item.accessToken) throw new Error('Comprador fixture sin token');
            tokens.push(item.accessToken);
        }
    }
    const seller=login(email('vendedor'));
    const idemToken=login(email('idempotencia'));
    const validators=[1,2,3,4].map(i=>login(email('validador'+i)));
    const resaleEntry=seedEntry(resale,seller,'perf-fixture-reventa-0001');
    must(post(`/entradas/${resaleEntry}/reventa`,{precio:10},seller,'publicar_reventa',[200]),200,'publicacion fixture');
    const validationEntry=seedEntry(validation,seller,'perf-fixture-validacion-0001');
    const qr=must(get(`/entradas/${validationEntry}/qr`,seller,'qr_preparacion'),200,'QR fixture').codigo;
    if (!qr) throw new Error('QR fixture vacio');
    const transferEntry=seedEntry(transfer,seller,'perf-fixture-transferencia-0001');
    console.log(`Preparacion lista: ${VUS} usuarios, ${STOCK} plazas limitadas; 7 escenarios.`);
    return {events,aforoEvent,dist,idem,resale,validation,transfer,tokens,seller,idemToken,validators,resaleEntry,validationEntry,qr,transferEntry};
}
function index() { return exec.scenario.iterationInTest; }
function errorDetail(r, prefix) { const j=json(r);return !!j && typeof j.errores?.general==='string' && j.errores.general.startsWith(prefix); }
function confirm(r, token) {
    const b=json(r);if (!b || !b.id) {check(r,{'reserva contiene id':()=>false});return false;}
    const c=buy(b.id,token), d=json(c);
    return check(c,{'compra 201 con una entrada':x=>x.status===201 && d && d.reservaId===b.id && Array.isArray(d.entradas) && d.entradas.length===1 && !!d.entradas[0].id});
}
export function catalogo(data) {
    const r=get('/eventos',null,'catalogo');const list=json(r);
    check(r,{'catalogo 200 con 9 eventos':x=>x.status===200 && Array.isArray(list) && list.length===9});
    const e=data.events[index()%data.events.length];
    const detail=get(`/eventos/${e.id}`,null,'detalle_evento');
    check(detail,{'detalle correcto':x=>x.status===200 && json(x)?.id===e.id});
    sleep(0.1);
}
export function aforo(data) {
    const i=index(), token=data.tokens[i];
    const r=reserve(data.aforoEvent,token,`perf-aforo-reserva-${i}-00000`,[201,409]);
    if (r.status===201) { if(confirm(r,token))okAforo.add(1);return; }
    if(check(r,{'rechazo solo por falta de plazas':x=>x.status===409 && errorDetail(x,'No quedan suficientes entradas disponibles')}))rejectedAforo.add(1);
}
export function distribuidas(data) {
    const i=index(), token=data.tokens[i];
    const r=reserve(data.dist[i%4],token,`perf-distribuida-${i}-00000`);
    if (check(r,{'reserva distribuida 201':x=>x.status===201}) && confirm(r,token))okDistributed.add(1);
}
export function idempotencia(data) {
    const r=reserve(data.idem,data.idemToken,'perf-idempotencia-misma-clave-0001');
    if(check(r,{'reintento reserva 201':x=>x.status===201}) && confirm(r,data.idemToken))okIdem.add(1);
}
export function reventa(data) {
    const i=index();
    const r=post(`/eventos/${data.resale.id}/reventas/comprar`,{tipoEntradaId:data.resale.type,precio:10,cantidad:1,clave:uuid(i)},data.tokens[i],'comprar_reventa',[200,409]);
    if (r.status===200) {if(check(r,{'reventa devuelve la entrada original':x=>Array.isArray(json(x)) && json(x).length===1 && json(x)[0]===data.resaleEntry}))okResale.add(1);return;}
    if(check(r,{'rechazo reventa sin oferta':x=>x.status===409 && errorDetail(x,'No quedan suficientes entradas a ese precio')}))rejectedResale.add(1);
}
export function validacion(data) {
    const r=post(`/validador/eventos/${data.validation.id}/validar`,{codigo:data.qr},data.validators[index()%4],'validar_qr',[200,409]);
    if(r.status===200){if(check(r,{'QR corresponde a la entrada':x=>json(x)?.entradaId===data.validationEntry}))okValidation.add(1);return;}
    if(check(r,{'rechazo QR ya utilizado':x=>x.status===409 && errorDetail(x,'Entrada ya utilizada')}))rejectedValidation.add(1);
}
export function transferencia(data) {
    const r=post(`/entradas/${data.transferEntry}/transferir`,{email:buyer(index())},data.seller,'transferir_entrada',[200,404]);
    if(r.status===200){check(r,{'transferencia aceptada':x=>x.status===200});okTransfer.add(1);return;}
    if(check(r,{'rechazo por no ser titular':x=>x.status===404 && errorDetail(x,'Entrada no encontrada')}))rejectedTransfer.add(1);
}
export function teardown(data) {
    const r=get('/compras/mis-compras',data.idemToken,'auditoria_idempotencia');
    check(r,{'unica compra idempotente visible':x=>x.status===200 && Array.isArray(json(x)) && json(x).length===1 && json(x)[0].entradas.length===1});
}
export function handleSummary(data) {
    const m=data.metrics;
    return { [__ENV.PERF_SUMMARY]:JSON.stringify(data,null,2), stdout: `\nPeticiones HTTP: ${m.http_reqs?.values?.count ?? 0}\nChecks correctos: ${m.checks?.values?.passes ?? 0}, fallidos: ${m.checks?.values?.fails ?? 0}\nConsulta los resultados HTML y la auditoria MySQL.\n` };
}
