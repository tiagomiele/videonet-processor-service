package br.com.videonet.processor.adapter.ffmpeg;

import br.com.videonet.processor.domain.processamento.VideoInvalidoException;
import br.com.videonet.processor.usecase.processamento.ExtratorFrames;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/** Extrai frames PNG com o ffmpeg ({@code -vf fps=N}), como o projeto base em Go. */
public class ExtratorFramesFfmpeg implements ExtratorFrames {

  private static final int TAMANHO_RESUMO_ERRO = 300;

  /** {@code frame_9999.png} antes de {@code frame_10000.png}. */
  static final Comparator<Path> ORDEM_NUMERICA =
      Comparator.comparingInt((Path f) -> f.getFileName().toString().length())
          .thenComparing(Comparator.naturalOrder());

  private final String executavel;
  private final Duration tempoLimite;
  private final String fps;

  public ExtratorFramesFfmpeg(String executavel, Duration tempoLimite, String fps) {
    this.executavel = executavel;
    this.tempoLimite = tempoLimite;
    this.fps = fps;
  }

  @Override
  public List<Path> extrair(Path video, Path pastaFrames) {
    Path saida = pastaFrames.resolveSibling("ffmpeg.log");
    Process processo = iniciar(video, pastaFrames, saida);
    try {
      if (!processo.waitFor(tempoLimite.toMillis(), TimeUnit.MILLISECONDS)) {
        processo.destroyForcibly().waitFor();
        throw new VideoInvalidoException(
            "o ffmpeg passou do tempo limite de " + tempoLimite.toSeconds() + " s");
      }
    } catch (InterruptedException e) {
      processo.destroyForcibly();
      Thread.currentThread().interrupt();
      throw new IllegalStateException("processamento interrompido", e);
    }
    if (processo.exitValue() != 0) {
      throw new VideoInvalidoException(
          "o ffmpeg não conseguiu ler o vídeo: " + resumo(saida, video));
    }
    List<Path> frames = listarFrames(pastaFrames);
    if (frames.isEmpty()) {
      throw new VideoInvalidoException("nenhum frame foi extraído do vídeo");
    }
    return frames;
  }

  private Process iniciar(Path video, Path pastaFrames, Path saida) {
    ProcessBuilder comando =
        new ProcessBuilder(
                executavel,
                "-nostdin",
                "-hide_banner",
                "-loglevel",
                "error",
                "-i",
                video.toString(),
                "-vf",
                // round=up: um clipe com menos de 1 s ainda gera o primeiro frame.
                "fps=" + fps + ":round=up",
                "-y",
                pastaFrames.resolve("frame_%04d.png").toString())
            .redirectErrorStream(true)
            .redirectOutput(saida.toFile());
    try {
      return comando.start();
    } catch (IOException e) {
      throw new UncheckedIOException("não foi possível executar o ffmpeg (" + executavel + ")", e);
    }
  }

  private static List<Path> listarFrames(Path pastaFrames) {
    try (Stream<Path> arquivos = Files.list(pastaFrames)) {
      return arquivos
          .filter(f -> f.getFileName().toString().endsWith(".png"))
          .sorted(ORDEM_NUMERICA)
          .toList();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** Últimas linhas da saída do ffmpeg, sem o caminho da pasta temporária. */
  private static String resumo(Path saida, Path video) {
    try {
      String texto =
          Files.readString(saida, StandardCharsets.UTF_8)
              .replace(video.toString(), "vídeo")
              .strip()
              .replaceAll("\\s+", " ");
      if (texto.isEmpty()) {
        return "sem detalhes";
      }
      return texto.length() > TAMANHO_RESUMO_ERRO
          ? "..." + texto.substring(texto.length() - TAMANHO_RESUMO_ERRO)
          : texto;
    } catch (IOException e) {
      return "sem detalhes";
    }
  }
}
