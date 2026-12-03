package br.com.videonet.processor.usecase.processamento;

import java.nio.file.Path;
import java.util.List;

public interface ExtratorFrames {

  /**
   * Extrai os frames do vídeo para {@code pastaFrames}, em ordem.
   *
   * @throws br.com.videonet.processor.domain.processamento.VideoInvalidoException se o vídeo não
   *     puder ser lido, nenhum frame for extraído ou o tempo limite acabar
   */
  List<Path> extrair(Path video, Path pastaFrames);
}
