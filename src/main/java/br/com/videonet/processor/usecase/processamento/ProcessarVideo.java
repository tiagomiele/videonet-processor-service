package br.com.videonet.processor.usecase.processamento;

import br.com.videonet.processor.domain.processamento.ComandoProcessamento;
import br.com.videonet.processor.domain.processamento.VideoInvalidoException;
import br.com.videonet.processor.usecase.mensageria.EventoProcessamentoPayload;
import br.com.videonet.processor.usecase.mensageria.Mensagem;
import br.com.videonet.processor.usecase.mensageria.ProcessarVideoPayload;
import br.com.videonet.processor.usecase.mensageria.PublicadorEventos;
import br.com.videonet.processor.usecase.mensageria.RegistroMensagensProcessadas;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Trata {@code video.processar}: avisa o início, baixa o vídeo, extrai os frames, envia o ZIP e
 * publica o resultado. Falhas definitivas ({@link VideoInvalidoException}) viram o evento {@code
 * falhou}; as demais exceções sobem para o retry do consumidor.
 */
public class ProcessarVideo {

  public enum Resultado {
    CONCLUIDO,
    FALHOU,
    REPETIDA
  }

  private final ArmazenamentoArquivos armazenamento;
  private final ExtratorFrames extrator;
  private final Compactador compactador;
  private final PublicadorEventos publicador;
  private final RegistroMensagensProcessadas registro;
  private final Transacao transacao;
  private final Path pastaTrabalho;

  public ProcessarVideo(
      ArmazenamentoArquivos armazenamento,
      ExtratorFrames extrator,
      Compactador compactador,
      PublicadorEventos publicador,
      RegistroMensagensProcessadas registro,
      Transacao transacao,
      Path pastaTrabalho) {
    this.armazenamento = armazenamento;
    this.extrator = extrator;
    this.compactador = compactador;
    this.publicador = publicador;
    this.registro = registro;
    this.transacao = transacao;
    this.pastaTrabalho = pastaTrabalho;
  }

  public Resultado executar(Mensagem<ProcessarVideoPayload> comando) {
    if (registro.jaProcessada(comando.messageId())) {
      return Resultado.REPETIDA;
    }
    ProcessarVideoPayload payload = comando.payload();
    ComandoProcessamento pedido;
    try {
      pedido =
          new ComandoProcessamento(payload.videoId(), payload.usuarioId(), payload.objetoVideo());
    } catch (IllegalArgumentException e) {
      if (payload.videoId() == null || payload.videoId().isBlank()) {
        throw e;
      }
      return finalizar(
          comando,
          EventoProcessamentoPayload.FALHOU,
          EventoProcessamentoPayload.falhou(
              payload.videoId(), "comando inválido: " + e.getMessage()),
          Resultado.FALHOU);
    }

    publicar(
        comando,
        EventoProcessamentoPayload.INICIADO,
        EventoProcessamentoPayload.iniciado(pedido.videoId()));
    Path pasta = criarPasta();
    try {
      Path video = pasta.resolve("entrada" + pedido.extensaoVideo());
      armazenamento.baixarVideo(pedido.objetoVideo(), video);
      Path pastaFrames = Files.createDirectory(pasta.resolve("frames"));
      List<Path> frames = extrator.extrair(video, pastaFrames);
      Path zip = pasta.resolve("frames.zip");
      compactador.compactar(frames, zip);
      armazenamento.enviarZip(pedido.objetoZip(), zip);
      return finalizar(
          comando,
          EventoProcessamentoPayload.CONCLUIDO,
          EventoProcessamentoPayload.concluido(pedido.videoId(), pedido.objetoZip(), frames.size()),
          Resultado.CONCLUIDO);
    } catch (VideoInvalidoException e) {
      return finalizar(
          comando,
          EventoProcessamentoPayload.FALHOU,
          EventoProcessamentoPayload.falhou(pedido.videoId(), e.getMessage()),
          Resultado.FALHOU);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    } finally {
      apagar(pasta);
    }
  }

  /** Usado quando as tentativas se esgotam: o Video Service precisa saber que o vídeo falhou. */
  public void publicarFalha(Mensagem<ProcessarVideoPayload> comando, String motivo) {
    publicar(
        comando,
        EventoProcessamentoPayload.FALHOU,
        EventoProcessamentoPayload.falhou(comando.payload().videoId(), motivo));
  }

  /**
   * Registra o comando e publica o resultado na mesma transação: se o broker não confirmar, o
   * registro é desfeito e o retry processa de novo.
   */
  private Resultado finalizar(
      Mensagem<ProcessarVideoPayload> comando,
      String tipo,
      EventoProcessamentoPayload evento,
      Resultado resultado) {
    return transacao.executar(
        () -> {
          if (!registro.registrarSeNova(comando.messageId())) {
            return Resultado.REPETIDA;
          }
          publicar(comando, tipo, evento);
          return resultado;
        });
  }

  private void publicar(
      Mensagem<ProcessarVideoPayload> comando, String tipo, EventoProcessamentoPayload evento) {
    publicador.publicar(Mensagem.nova(tipo, comando.correlationId(), evento));
  }

  private Path criarPasta() {
    try {
      Files.createDirectories(pastaTrabalho);
      return Files.createTempDirectory(pastaTrabalho, "video-");
    } catch (IOException e) {
      throw new UncheckedIOException("não foi possível criar a pasta de trabalho", e);
    }
  }

  private static void apagar(Path pasta) {
    try (Stream<Path> caminhos = Files.walk(pasta)) {
      caminhos.sorted(Comparator.reverseOrder()).forEach(ProcessarVideo::apagarArquivo);
    } catch (IOException | UncheckedIOException e) {
      System.getLogger(ProcessarVideo.class.getName())
          .log(System.Logger.Level.WARNING, "Não foi possível apagar " + pasta, e);
    }
  }

  private static void apagarArquivo(Path caminho) {
    try {
      Files.deleteIfExists(caminho);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
