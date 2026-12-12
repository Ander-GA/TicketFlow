import { ListPage, ListPageControls } from '../../core/ui/list-page';
import { feedbackSignal } from '../../core/ui/feedback';
import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal, viewChild, ElementRef } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';
import { OrganizerEventsService } from '../../core/services/organizer-events.service';
import { SessionStore } from '../../core/auth/session.store';
import { apiErrorMessage } from '../../core/models/api-errors';
import { ValidationService, type ValidationResult } from '../../core/services/validation.service';
import type { Observable } from 'rxjs';
import type { EventItem } from '../../core/models/event.model';

@Component({
  selector: 'app-assigned-events',
  imports: [ListPageControls, DatePipe, RouterLink],
  templateUrl: './assigned-events.html',
  styleUrl: './assigned-events.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AssignedEvents {
  private readonly api = inject(OrganizerEventsService);
  private readonly destroy = inject(DestroyRef);
  private readonly router = inject(Router);
  readonly session = inject(SessionStore);
  readonly events = signal<EventItem[]>([]);
  readonly selected = signal<EventItem | null>(null);
  readonly loading = signal(true);
  readonly error = feedbackSignal<string>('', 'error');
  readonly search = signal('');
  readonly ordered = computed(() => this.events().filter(e=>[e.titulo,e.ubicacion].join(' ').toLocaleLowerCase().includes(this.search().trim().toLocaleLowerCase())).sort((a,b) => a.fechaInicio.localeCompare(b.fechaInicio)));
  readonly page = new ListPage(this.ordered);
  private readonly validation = inject(ValidationService);
  private readonly video = viewChild<ElementRef<HTMLVideoElement>>('video');
  private stream?: MediaStream;
  private cameraGeneration = 0;
  readonly camera = signal(false);
  readonly cameraError = signal('');
  readonly busy = signal(false);
  readonly code = signal('');
  readonly result = signal<ValidationResult | null>(null);
  readonly rejection = signal('');
  constructor() {
    this.destroy.onDestroy(() => this.stopCamera());
    this.load();
  }

  open(event: EventItem | null) {
    if (this.busy()) return;
    this.stopCamera();
    this.selected.set(event);
    this.result.set(null); this.rejection.set(''); this.code.set(''); this.cameraError.set('');
  }

  async startCamera() {
    if (this.camera() || this.busy()) return;
    this.cameraError.set('');
    const generation = ++this.cameraGeneration;
    try {
      if (!navigator.mediaDevices?.getUserMedia) throw new Error('Cámara no disponible');
      const stream = await navigator.mediaDevices.getUserMedia({video: {facingMode: {ideal: 'environment'}}, audio: false});
      if (generation !== this.cameraGeneration || !this.selected()) {
        stream.getTracks().forEach(t => t.stop()); return;
      }
      this.stream = stream;
      this.camera.set(true);
      // El vídeo está siempre presente para evitar carreras con el renderizado.
      const video = this.video()?.nativeElement;
      if (!video) throw new Error('Cámara no disponible');
      video.srcObject = stream;
      await video.play();
    } catch {
      if (generation !== this.cameraGeneration) return;
      this.stopCamera();
      this.cameraError.set('No se pudo abrir la cámara. Usa HTTPS o localhost, concede permiso o introduce el código manualmente.');
    }
  }

  stopCamera() {
    ++this.cameraGeneration;
    this.stream?.getTracks().forEach(t => t.stop());
    this.stream = undefined;
    const video = this.video()?.nativeElement;
    if (video) video.srcObject = null;
    this.camera.set(false);
  }

  scan() {
    const event = this.selected();
    const video = this.video()?.nativeElement;
    if (!event || !video || !this.camera() || this.busy()) return;
    if (!video.videoWidth || !video.videoHeight) {
      this.cameraError.set('Espera a que la cámara esté lista.'); return;
    }
    const canvas = document.createElement('canvas');
    const side = 480;
    canvas.width = canvas.height = side;
    const ctx = canvas.getContext('2d', {willReadFrequently: true});
    if (!ctx) { this.cameraError.set('No se pudo capturar la imagen.'); return; }
    const crop = Math.min(video.videoWidth, video.videoHeight);
    ctx.drawImage(video, (video.videoWidth-crop)/2, (video.videoHeight-crop)/2, crop, crop, 0, 0, side, side);
    const rgba = ctx.getImageData(0, 0, side, side).data;
    const gray = new Uint8Array(side * side);
    for (let i=0; i<gray.length; i++) gray[i] = (rgba[i*4]*77 + rgba[i*4+1]*150 + rgba[i*4+2]*29) >> 8;
    this.submit(this.validation.scan(event.id, gray.buffer));
  }

  validateCode() {
    const event = this.selected();
    if (!event || this.busy()) return;
    const code = this.code().trim();
    if (!/^TF2:[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/.test(code)) {
      this.result.set(null); this.rejection.set('Código QR no válido.'); return;
    }
    this.submit(this.validation.validate(event.id, code));
  }

  private submit(request: Observable<ValidationResult>) {
    if (this.busy()) return;
    this.busy.set(true); this.result.set(null); this.rejection.set(''); this.cameraError.set('');
    request.pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: result => { this.result.set(result); this.code.set(''); this.busy.set(false); },
      error: e => {
        this.rejection.set(apiErrorMessage(e)); this.busy.set(false);
        if (!this.session.token()) { this.stopCamera(); void this.router.navigate(['/acceso'], {queryParams: {sesionNoValida: '1'}}); }
      },
    });
  }
  load() {
    if (this.busy()) return;
    this.stopCamera();
    this.result.set(null); this.rejection.set(''); this.code.set(''); this.cameraError.set('');
    this.loading.set(true); this.error.set('');
    this.api.validatorEvents().pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: events => { this.events.set(events); this.loading.set(false);
        if (this.selected()) this.selected.set(events.find(e => e.id === this.selected()?.id) ?? null);
      },
      error: e => { this.loading.set(false); this.events.set([]); this.selected.set(null); this.error.set(apiErrorMessage(e));
        if (!this.session.token()) void this.router.navigate(['/acceso'], {queryParams: {sesionNoValida: '1'}});
      },
    });
  }
}
