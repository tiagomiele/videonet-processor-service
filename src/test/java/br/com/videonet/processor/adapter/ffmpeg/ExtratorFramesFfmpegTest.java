package br.com.videonet.processor.adapter.ffmpeg;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.videonet.processor.domain.processamento.VideoInvalidoException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ExtratorFramesFfmpegTest {

  @TempDir Path pasta;

  private final ExtratorFramesFfmpeg extrator =
      new ExtratorFramesFfmpeg("ffmpeg", Duration.ofSeconds(60), "1");

  @Test
  void extraiUmFramePorSegundoEmOrdem() throws Exception {
    Path video = VideosDeTeste.gerar(pasta.resolve("amostra.mp4"), 3);
    Path frames = Files.createDirectory(pasta.resolve("frames"));

    List<Path> extraidos = extrator.extrair(video, frames);

    assertThat(extraidos).hasSizeBetween(3, 4);
    assertThat(extraidos.get(0).getFileName()).hasToString("frame_0001.png");
    assertThat(extraidos).isSorted();
  }

  @Test
  void clipeComMenosDeUmSegundoGeraUmFrame() throws Exception {
    Path video = VideosDeTeste.gerar(pasta.resolve("curto.mp4"), "0.4");
    Path frames = Files.createDirectory(pasta.resolve("frames"));

    assertThat(extrator.extrair(video, frames)).hasSize(1);
  }

  @Test
  void ordenaPeloNumeroDoFrameAcimaDe9999() {
    List<Path> frames =
        java.util.stream.Stream.of("frame_10000.png", "frame_9999.png", "frame_1001.png")
            .map(Path::of)
            .sorted(ExtratorFramesFfmpeg.ORDEM_NUMERICA)
            .toList();

    assertThat(frames)
        .extracting(Path::toString)
        .containsExactly("frame_1001.png", "frame_9999.png", "frame_10000.png");
  }

  @Test
  void videoCorrompidoViraFalhaDefinitivaSemOCaminhoTemporario() throws Exception {
    Path video = Files.write(pasta.resolve("corrompido.mp4"), new byte[] {1, 2, 3, 4, 5});
    Path frames = Files.createDirectory(pasta.resolve("frames"));

    assertThatThrownBy(() -> extrator.extrair(video, frames))
        .isInstanceOf(VideoInvalidoException.class)
        .hasMessageStartingWith("o ffmpeg não conseguiu ler o vídeo:")
        .hasMessageNotContaining(pasta.toString());
  }

  @Test
  void tempoLimiteEsgotadoViraFalhaDefinitiva() throws Exception {
    Path video = VideosDeTeste.gerar(pasta.resolve("amostra.mp4"), 2);
    Path frames = Files.createDirectory(pasta.resolve("frames"));
    ExtratorFramesFfmpeg apressado = new ExtratorFramesFfmpeg("ffmpeg", Duration.ofMillis(1), "1");

    assertThatThrownBy(() -> apressado.extrair(video, frames))
        .isInstanceOf(VideoInvalidoException.class)
        .hasMessageContaining("tempo limite");
  }

  @Test
  void semFramesViraFalhaDefinitiva() throws Exception {
    Path frames = Files.createDirectory(pasta.resolve("frames"));
    ExtratorFramesFfmpeg semSaida = new ExtratorFramesFfmpeg("true", Duration.ofSeconds(5), "1");

    assertThatThrownBy(() -> semSaida.extrair(pasta.resolve("x.mp4"), frames))
        .isInstanceOf(VideoInvalidoException.class)
        .hasMessage("nenhum frame foi extraído do vídeo");
  }

  @Test
  void erroSemSaidaTemResumoPadrao() throws Exception {
    Path frames = Files.createDirectory(pasta.resolve("frames"));
    ExtratorFramesFfmpeg falso = new ExtratorFramesFfmpeg("false", Duration.ofSeconds(5), "1");

    assertThatThrownBy(() -> falso.extrair(pasta.resolve("x.mp4"), frames))
        .hasMessageEndingWith("sem detalhes");
  }

  @Test
  void ffmpegAusenteEErroDeAmbiente() throws Exception {
    Path frames = Files.createDirectory(pasta.resolve("frames"));
    ExtratorFramesFfmpeg ausente =
        new ExtratorFramesFfmpeg("ffmpeg-que-nao-existe", Duration.ofSeconds(5), "1");

    assertThatThrownBy(() -> ausente.extrair(pasta.resolve("x.mp4"), frames))
        .isInstanceOf(UncheckedIOException.class)
        .hasMessageContaining("ffmpeg-que-nao-existe");
  }
}
