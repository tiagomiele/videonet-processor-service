package br.com.videonet.processor.domain.processamento;

/**
 * Falha definitiva: repetir o processamento daria o mesmo resultado (vídeo corrompido, sem frames,
 * tempo do ffmpeg esgotado ou arquivo ausente). A mensagem vira o motivo do evento de falha.
 */
public class VideoInvalidoException extends RuntimeException {

  public VideoInvalidoException(String motivo) {
    super(motivo);
  }
}
