package br.com.videonet.processor.domain.processamento;

/**
 * Pedido de extração de frames de um vídeo já enviado ao armazenamento.
 *
 * @param objetoVideo chave do vídeo no bucket de vídeos
 */
public record ComandoProcessamento(String videoId, String usuarioId, String objetoVideo) {

  public ComandoProcessamento {
    exigirTexto(videoId, "videoId");
    exigirTexto(usuarioId, "usuarioId");
    exigirTexto(objetoVideo, "objetoVideo");
    if (videoId.contains("/") || usuarioId.contains("/")) {
      throw new IllegalArgumentException("videoId e usuarioId não podem conter '/'");
    }
  }

  /** Chave do ZIP no bucket de ZIPs: {@code zips/<usuario>/<video>.zip}. */
  public String objetoZip() {
    return "zips/" + usuarioId + "/" + videoId + ".zip";
  }

  /** Extensão do vídeo (com ponto) para o arquivo temporário; vazia se não houver. */
  public String extensaoVideo() {
    String nome = objetoVideo.substring(objetoVideo.lastIndexOf('/') + 1);
    int ponto = nome.lastIndexOf('.');
    String extensao = ponto > 0 ? nome.substring(ponto) : "";
    return extensao.matches("\\.[A-Za-z0-9]{1,10}") ? extensao.toLowerCase() : "";
  }

  private static void exigirTexto(String valor, String campo) {
    if (valor == null || valor.isBlank()) {
      throw new IllegalArgumentException(campo + " é obrigatório");
    }
  }
}
