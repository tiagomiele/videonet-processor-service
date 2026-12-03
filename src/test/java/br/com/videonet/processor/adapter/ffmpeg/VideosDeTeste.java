package br.com.videonet.processor.adapter.ffmpeg;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

/** Gera um vídeo pequeno com o próprio ffmpeg ({@code testsrc}), sem binário no repositório. */
public final class VideosDeTeste {

  private VideosDeTeste() {}

  public static Path gerar(Path destino, int segundos) throws IOException, InterruptedException {
    return gerar(destino, String.valueOf(segundos));
  }

  public static Path gerar(Path destino, String segundos) throws IOException, InterruptedException {
    Process processo =
        new ProcessBuilder(
                "ffmpeg",
                "-nostdin",
                "-loglevel",
                "error",
                "-f",
                "lavfi",
                "-i",
                "testsrc=duration=" + segundos + ":size=160x120:rate=10",
                "-pix_fmt",
                "yuv420p",
                "-y",
                destino.toString())
            .inheritIO()
            .start();
    if (!processo.waitFor(60, TimeUnit.SECONDS) || processo.exitValue() != 0) {
      throw new IllegalStateException("não foi possível gerar o vídeo de teste");
    }
    return destino;
  }
}
