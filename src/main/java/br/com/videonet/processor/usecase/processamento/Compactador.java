package br.com.videonet.processor.usecase.processamento;

import java.nio.file.Path;
import java.util.List;

public interface Compactador {

  void compactar(List<Path> arquivos, Path zip);
}
