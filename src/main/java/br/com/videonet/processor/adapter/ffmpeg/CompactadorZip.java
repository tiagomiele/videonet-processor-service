package br.com.videonet.processor.adapter.ffmpeg;

import br.com.videonet.processor.usecase.processamento.Compactador;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** ZIP com os frames na raiz, pelo nome do arquivo. */
public class CompactadorZip implements Compactador {

  @Override
  public void compactar(List<Path> arquivos, Path zip) {
    try (OutputStream saida = Files.newOutputStream(zip);
        ZipOutputStream zipSaida = new ZipOutputStream(saida)) {
      for (Path arquivo : arquivos) {
        zipSaida.putNextEntry(new ZipEntry(arquivo.getFileName().toString()));
        Files.copy(arquivo, zipSaida);
        zipSaida.closeEntry();
      }
    } catch (IOException e) {
      throw new UncheckedIOException("não foi possível gerar o ZIP", e);
    }
  }
}
