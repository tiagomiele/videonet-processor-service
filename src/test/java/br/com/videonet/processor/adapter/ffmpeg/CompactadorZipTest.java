package br.com.videonet.processor.adapter.ffmpeg;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CompactadorZipTest {

  @TempDir Path pasta;

  @Test
  void colocaCadaArquivoNaRaizDoZip() throws Exception {
    Path a = Files.writeString(pasta.resolve("frame_0001.png"), "a");
    Path b = Files.writeString(pasta.resolve("frame_0002.png"), "bb");
    Path zip = pasta.resolve("frames.zip");

    new CompactadorZip().compactar(List.of(a, b), zip);

    try (ZipFile arquivo = new ZipFile(zip.toFile())) {
      assertThat(arquivo.stream().map(e -> e.getName()))
          .containsExactly("frame_0001.png", "frame_0002.png");
      assertThat(
              new String(arquivo.getInputStream(arquivo.getEntry("frame_0002.png")).readAllBytes()))
          .isEqualTo("bb");
    }
  }

  @Test
  void arquivoAusenteViraErro() {
    Path zip = pasta.resolve("frames.zip");

    assertThatThrownBy(() -> new CompactadorZip().compactar(List.of(pasta.resolve("nao")), zip))
        .isInstanceOf(UncheckedIOException.class);
  }
}
