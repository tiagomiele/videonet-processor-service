package br.com.videonet.processor.usecase.processamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.videonet.processor.domain.processamento.VideoInvalidoException;
import br.com.videonet.processor.usecase.mensageria.EventoProcessamentoPayload;
import br.com.videonet.processor.usecase.mensageria.FalhaPublicacaoException;
import br.com.videonet.processor.usecase.mensageria.Mensagem;
import br.com.videonet.processor.usecase.mensageria.ProcessarVideoPayload;
import br.com.videonet.processor.usecase.mensageria.PublicadorEventos;
import br.com.videonet.processor.usecase.mensageria.RegistroMensagensProcessadas;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProcessarVideoTest {

  @TempDir Path trabalho;

  private final FakeArmazenamento armazenamento = new FakeArmazenamento();
  private final FakeExtrator extrator = new FakeExtrator();
  private final FakePublicador publicador = new FakePublicador();
  private final FakeRegistro registro = new FakeRegistro();
  private ProcessarVideo processar;

  @BeforeEach
  void montar() {
    Compactador compactador =
        (arquivos, zip) -> {
          try {
            Files.writeString(zip, "zip:" + arquivos.size());
          } catch (IOException e) {
            throw new UncheckedIOException(e);
          }
        };
    processar =
        new ProcessarVideo(
            armazenamento, extrator, compactador, publicador, registro, registro, trabalho);
  }

  @Test
  void sucessoPublicaIniciadoEConcluidoEnviaZipERegistra() {
    Mensagem<ProcessarVideoPayload> comando = comando("m1", "v1");

    assertThat(processar.executar(comando)).isEqualTo(ProcessarVideo.Resultado.CONCLUIDO);

    assertThat(publicador.tipos())
        .containsExactly(EventoProcessamentoPayload.INICIADO, EventoProcessamentoPayload.CONCLUIDO);
    EventoProcessamentoPayload concluido = publicador.eventos.get(1).payload();
    assertThat(concluido.objetoZip()).isEqualTo("zips/u1/v1.zip");
    assertThat(concluido.quantidadeFrames()).isEqualTo(3);
    assertThat(publicador.eventos).allMatch(e -> e.correlationId().equals("v1"));
    assertThat(armazenamento.zipsEnviados).containsExactly("zips/u1/v1.zip=zip:3");
    assertThat(armazenamento.videoBaixadoComo).endsWith("entrada.mp4");
    assertThat(registro.processadas).containsExactly("m1");
    assertThat(pastaVazia()).isTrue();
  }

  @Test
  void mensagemJaProcessadaEIgnorada() {
    registro.processadas.add("m1");

    assertThat(processar.executar(comando("m1", "v1")))
        .isEqualTo(ProcessarVideo.Resultado.REPETIDA);
    assertThat(publicador.eventos).isEmpty();
  }

  @Test
  void outraReplicaTerminouAntesNaoPublicaDeNovo() {
    registro.recusarRegistro = true;

    assertThat(processar.executar(comando("m1", "v1")))
        .isEqualTo(ProcessarVideo.Resultado.REPETIDA);
    assertThat(publicador.tipos()).containsExactly(EventoProcessamentoPayload.INICIADO);
  }

  @Test
  void videoInvalidoPublicaFalhaComOMotivo() {
    extrator.falha = new VideoInvalidoException("o ffmpeg não conseguiu ler o vídeo");

    assertThat(processar.executar(comando("m1", "v1"))).isEqualTo(ProcessarVideo.Resultado.FALHOU);

    assertThat(publicador.tipos())
        .containsExactly(EventoProcessamentoPayload.INICIADO, EventoProcessamentoPayload.FALHOU);
    assertThat(publicador.eventos.get(1).payload().motivo())
        .isEqualTo("o ffmpeg não conseguiu ler o vídeo");
    assertThat(registro.processadas).containsExactly("m1");
    assertThat(pastaVazia()).isTrue();
  }

  @Test
  void comandoInvalidoComVideoIdPublicaFalha() {
    Mensagem<ProcessarVideoPayload> comando =
        Mensagem.nova(ProcessarVideoPayload.TIPO, "v1", new ProcessarVideoPayload("v1", "u1", ""));

    assertThat(processar.executar(comando)).isEqualTo(ProcessarVideo.Resultado.FALHOU);
    assertThat(publicador.tipos()).containsExactly(EventoProcessamentoPayload.FALHOU);
    assertThat(publicador.eventos.get(0).payload().motivo()).contains("objetoVideo");
  }

  @Test
  void comandoSemVideoIdSobeParaODlq() {
    Mensagem<ProcessarVideoPayload> comando =
        Mensagem.nova(ProcessarVideoPayload.TIPO, "c", new ProcessarVideoPayload(null, "u1", "o"));

    assertThatThrownBy(() -> processar.executar(comando))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(publicador.eventos).isEmpty();
  }

  @Test
  void falhaTemporariaSobeParaORetryEApagaAPasta() {
    armazenamento.falhaEnvio = new IllegalStateException("MinIO fora do ar");

    assertThatThrownBy(() -> processar.executar(comando("m1", "v1")))
        .hasMessage("MinIO fora do ar");
    assertThat(registro.processadas).isEmpty();
    assertThat(pastaVazia()).isTrue();
  }

  @Test
  void falhaAoPublicarResultadoDesfazORegistro() {
    publicador.falharNo = EventoProcessamentoPayload.CONCLUIDO;

    assertThatThrownBy(() -> processar.executar(comando("m1", "v1")))
        .isInstanceOf(FalhaPublicacaoException.class);
    assertThat(registro.processadas).isEmpty();
  }

  @Test
  void pastaDeTrabalhoInacessivelESobeComoErro() throws IOException {
    Path arquivo = Files.writeString(trabalho.resolve("arquivo"), "x");
    ProcessarVideo semPasta =
        new ProcessarVideo(
            armazenamento, extrator, (a, z) -> {}, publicador, registro, registro, arquivo);

    assertThatThrownBy(() -> semPasta.executar(comando("m1", "v1")))
        .isInstanceOf(UncheckedIOException.class);
  }

  @Test
  void publicarFalhaUsaOCorrelationIdDoComando() {
    processar.publicarFalha(comando("m1", "v9"), "tentativas esgotadas");

    assertThat(publicador.eventos)
        .singleElement()
        .satisfies(
            e -> {
              assertThat(e.tipo()).isEqualTo(EventoProcessamentoPayload.FALHOU);
              assertThat(e.correlationId()).isEqualTo("v9");
              assertThat(e.payload().motivo()).isEqualTo("tentativas esgotadas");
            });
  }

  private boolean pastaVazia() {
    try (Stream<Path> itens = Files.list(trabalho)) {
      return itens.findAny().isEmpty();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static Mensagem<ProcessarVideoPayload> comando(String messageId, String videoId) {
    return new Mensagem<>(
        messageId,
        videoId,
        ProcessarVideoPayload.TIPO,
        java.time.Instant.now(),
        new ProcessarVideoPayload(videoId, "u1", "videos/u1/" + videoId + ".mp4"));
  }

  static class FakeArmazenamento implements ArmazenamentoArquivos {
    final List<String> zipsEnviados = new ArrayList<>();
    String videoBaixadoComo;
    RuntimeException falhaEnvio;

    @Override
    public void baixarVideo(String objetoVideo, Path destino) {
      videoBaixadoComo = destino.toString();
      try {
        Files.writeString(destino, "video");
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
    }

    @Override
    public void enviarZip(String objetoZip, Path zip) {
      if (falhaEnvio != null) {
        throw falhaEnvio;
      }
      try {
        zipsEnviados.add(objetoZip + "=" + Files.readString(zip));
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
    }
  }

  static class FakeExtrator implements ExtratorFrames {
    RuntimeException falha;

    @Override
    public List<Path> extrair(Path video, Path pastaFrames) {
      if (falha != null) {
        throw falha;
      }
      List<Path> frames = new ArrayList<>();
      for (int i = 1; i <= 3; i++) {
        try {
          frames.add(Files.writeString(pastaFrames.resolve("frame_000" + i + ".png"), "png"));
        } catch (IOException e) {
          throw new UncheckedIOException(e);
        }
      }
      return frames;
    }
  }

  static class FakePublicador implements PublicadorEventos {
    final List<Mensagem<EventoProcessamentoPayload>> eventos = new ArrayList<>();
    String falharNo;

    @Override
    public void publicar(Mensagem<EventoProcessamentoPayload> evento) {
      if (evento.tipo().equals(falharNo)) {
        throw new FalhaPublicacaoException("sem confirmação", null);
      }
      eventos.add(evento);
    }

    List<String> tipos() {
      return eventos.stream().map(Mensagem::tipo).toList();
    }
  }

  /** Registro e transação em memória: uma exceção no bloco desfaz o que ele registrou. */
  static class FakeRegistro implements RegistroMensagensProcessadas, Transacao {
    final Set<String> processadas = new HashSet<>();
    boolean recusarRegistro;

    @Override
    public boolean jaProcessada(String messageId) {
      return processadas.contains(messageId);
    }

    @Override
    public boolean registrarSeNova(String messageId) {
      return !recusarRegistro && processadas.add(messageId);
    }

    @Override
    public <T> T executar(Supplier<T> bloco) {
      Set<String> antes = new HashSet<>(processadas);
      try {
        return bloco.get();
      } catch (RuntimeException e) {
        processadas.retainAll(antes);
        throw e;
      }
    }
  }
}
