package br.com.videonet.processor.usecase.processamento;

import java.nio.file.Path;

/** Buckets de vídeos e de ZIPs (MinIO local, S3 na AWS). */
public interface ArmazenamentoArquivos {

  /**
   * Baixa o vídeo para {@code destino}.
   *
   * @throws br.com.videonet.processor.domain.processamento.VideoInvalidoException se o objeto não
   *     existir
   */
  void baixarVideo(String objetoVideo, Path destino);

  void enviarZip(String objetoZip, Path zip);
}
