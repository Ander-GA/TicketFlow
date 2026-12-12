package com.tfg.ticketflow.service;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import javax.imageio.ImageIO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.qrcode.QRCodeWriter;
import com.tfg.ticketflow.dto.compra.EntradaQrDTO;
import com.tfg.ticketflow.entity.Entrada;
import com.tfg.ticketflow.entity.Evento;
import com.tfg.ticketflow.entity.Usuario;
import com.tfg.ticketflow.exception.ConflictoNegocioException;
import com.tfg.ticketflow.exception.RecursoNoEncontradoException;
import com.tfg.ticketflow.repository.EntradaRepository;
import com.tfg.ticketflow.repository.UsuarioRepository;

@Service
public class EntradaQrService {
    private final EntradaRepository entradas;
    private final UsuarioRepository usuarios;
    private final EntradaQrCodec codec;

    public EntradaQrService(EntradaRepository entradas, UsuarioRepository usuarios, EntradaQrCodec codec) {
        this.entradas = entradas;
        this.usuarios = usuarios;
        this.codec = codec;
    }

    @Transactional(readOnly = true)
    public EntradaQrDTO generar(Long id, String email) {
        Usuario usuario = usuarios.findByEmail(email).orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado."));
        if (!Boolean.TRUE.equals(usuario.getActivo()) ||
                (usuario.getRol() != Usuario.Rol.COMPRADOR && usuario.getRol() != Usuario.Rol.ORGANIZADOR)) {
            throw new ConflictoNegocioException("No puedes consultar códigos de entrada.");
        }
        Entrada entrada = entradas.findByIdAndPropietarioId(id, usuario.getId())
                .orElseThrow(() -> new RecursoNoEncontradoException("No se ha encontrado tu entrada."));
        if (entrada.getEstado() != Entrada.EstadoEntrada.VIGENTE ||
                entrada.getEvento().getEstado() != Evento.EstadoEvento.PUBLICADO) {
            throw new ConflictoNegocioException("La entrada no dispone de acceso vigente.");
        }
        String token = codec.emitir(entrada.getCodigo());
        return new EntradaQrDTO(imagen(token), token);
    }

    private String imagen(String token) {
        try {
            var matrix = new QRCodeWriter().encode(token, BarcodeFormat.QR_CODE, 320, 320);
            BufferedImage image = new BufferedImage(matrix.getWidth(), matrix.getHeight(), BufferedImage.TYPE_BYTE_BINARY);
            for (int y = 0; y < matrix.getHeight(); y++) {
                for (int x = 0; x < matrix.getWidth(); x++) {
                    image.setRGB(x, y, matrix.get(x, y) ? 0xff000000 : 0xffffffff);
                }
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (!ImageIO.write(image, "png", out)) throw new IOException("PNG no disponible");
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (WriterException | IOException ex) {
            throw new IllegalStateException("No se pudo generar la imagen QR", ex);
        }
    }
}
