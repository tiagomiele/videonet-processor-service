package br.com.videonet.processor.usecase.mensageria;

/**
 * Payload dos eventos de {@code video.eventos}. Cada tipo usa só parte dos campos: {@code iniciado}
 * tem {@code videoId}; {@code concluido} acrescenta {@code objetoZip} e {@code quantidadeFrames};
 * {@code falhou} acrescenta {@code motivo}.
 */
public record EventoProcessamentoPayload(
    String videoId, String objetoZip, Integer quantidadeFrames, String motivo) {

  public static final String INICIADO = "video.processamento.iniciado";
  public static final String CONCLUIDO = "video.processamento.concluido";
  public static final String FALHOU = "video.processamento.falhou";

  /** Tamanho da coluna {@code motivo_erro} no Video Service. */
  public static final int TAMANHO_MAXIMO_MOTIVO = 500;

  public static EventoProcessamentoPayload iniciado(String videoId) {
    return new EventoProcessamentoPayload(videoId, null, null, null);
  }

  public static EventoProcessamentoPayload concluido(
      String videoId, String objetoZip, int quantidadeFrames) {
    return new EventoProcessamentoPayload(videoId, objetoZip, quantidadeFrames, null);
  }

  public static EventoProcessamentoPayload falhou(String videoId, String motivo) {
    String texto = motivo == null || motivo.isBlank() ? "falha no processamento" : motivo.strip();
    if (texto.length() > TAMANHO_MAXIMO_MOTIVO) {
      texto = texto.substring(0, TAMANHO_MAXIMO_MOTIVO - 3) + "...";
    }
    return new EventoProcessamentoPayload(videoId, null, null, texto);
  }
}
