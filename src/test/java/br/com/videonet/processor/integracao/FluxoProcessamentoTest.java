package br.com.videonet.processor.integracao;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.videonet.processor.adapter.ffmpeg.VideosDeTeste;
import br.com.videonet.processor.usecase.mensageria.EventoProcessamentoPayload;
import br.com.videonet.processor.usecase.mensageria.Mensagem;
import br.com.videonet.processor.usecase.mensageria.ProcessarVideoPayload;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;

class FluxoProcessamentoTest extends IntegracaoBase {

  private static final String EXCHANGE = "videonet.comandos";
  private static final String FILA = "video.processar";
  private static final String EVENTOS = "video.eventos";

  @Autowired private RabbitTemplate rabbit;
  @Autowired private AmqpAdmin admin;
  @Autowired private S3Client s3;
  @Autowired private ObjectMapper json;
  @Autowired private TestRestTemplate rest;

  @TempDir Path pasta;

  @BeforeEach
  void limpar() {
    criarBucket(BUCKET_VIDEOS);
    criarBucket(BUCKET_ZIPS);
    admin.purgeQueue(EVENTOS, false);
    admin.purgeQueue(FILA + ".dlq", false);
  }

  @Test
  void videoRealViraZipComOsFramesEComandoRepetidoEIgnorado() throws Exception {
    String videoId = UUID.randomUUID().toString();
    Path video = VideosDeTeste.gerar(pasta.resolve("aula.mp4"), 3);
    s3.putObject(r -> r.bucket(BUCKET_VIDEOS).key("videos/u1/" + videoId + ".mp4"), video);
    Mensagem<ProcessarVideoPayload> comando = comando(videoId, "videos/u1/" + videoId + ".mp4");

    rabbit.convertAndSend(EXCHANGE, FILA, comando);

    assertThat(proximoEvento().tipo()).isEqualTo(EventoProcessamentoPayload.INICIADO);
    Mensagem<EventoProcessamentoPayload> concluido = proximoEvento();
    assertThat(concluido.tipo()).isEqualTo(EventoProcessamentoPayload.CONCLUIDO);
    assertThat(concluido.correlationId()).isEqualTo(videoId);
    assertThat(concluido.payload().objetoZip()).isEqualTo("zips/u1/" + videoId + ".zip");
    assertThat(concluido.payload().quantidadeFrames()).isBetween(3, 4);
    assertThat(entradasDoZip(concluido.payload().objetoZip()))
        .isEqualTo(concluido.payload().quantidadeFrames());

    rabbit.convertAndSend(EXCHANGE, FILA, comando);
    assertThat(rabbit.receive(EVENTOS, 3000)).isNull();

    assertThat(rest.getForObject("/actuator/prometheus", String.class))
        .contains(
            "videonet_processamento_seconds_count{application=\"videonet-processor-service\",resultado=\"concluido\"}")
        .contains("resultado=\"repetida\"")
        .contains("videonet_processamento_seconds_bucket{");
  }

  @Test
  void arquivoCorrompidoPublicaFalhaComMotivo() throws Exception {
    String videoId = UUID.randomUUID().toString();
    String objeto = "videos/u1/" + videoId + ".mp4";
    s3.putObject(r -> r.bucket(BUCKET_VIDEOS).key(objeto), RequestBody.fromString("nao-e-video"));

    rabbit.convertAndSend(EXCHANGE, FILA, comando(videoId, objeto));

    assertThat(proximoEvento().tipo()).isEqualTo(EventoProcessamentoPayload.INICIADO);
    Mensagem<EventoProcessamentoPayload> falhou = proximoEvento();
    assertThat(falhou.tipo()).isEqualTo(EventoProcessamentoPayload.FALHOU);
    assertThat(falhou.payload().motivo()).startsWith("o ffmpeg não conseguiu ler o vídeo");
  }

  @Test
  void arquivoAusentePublicaFalha() throws Exception {
    String videoId = UUID.randomUUID().toString();

    rabbit.convertAndSend(EXCHANGE, FILA, comando(videoId, "videos/u1/nao-existe.mp4"));

    proximoEvento();
    assertThat(proximoEvento().payload().motivo())
        .isEqualTo("o arquivo do vídeo não foi encontrado no armazenamento");
  }

  @Test
  void falhaTemporariaEsgotaAsTentativasPublicaFalhaEVaiParaADlq() throws Exception {
    String videoId = UUID.randomUUID().toString();
    Path video = VideosDeTeste.gerar(pasta.resolve("aula.mp4"), 1);
    String objeto = "videos/u1/" + videoId + ".mp4";
    s3.putObject(r -> r.bucket(BUCKET_VIDEOS).key(objeto), video);
    apagarBucket(BUCKET_ZIPS);

    rabbit.convertAndSend(EXCHANGE, FILA, comando(videoId, objeto));

    Mensagem<EventoProcessamentoPayload> ultimo = proximoEvento();
    while (ultimo.tipo().equals(EventoProcessamentoPayload.INICIADO)) {
      ultimo = proximoEvento();
    }
    assertThat(ultimo.tipo()).isEqualTo(EventoProcessamentoPayload.FALHOU);
    assertThat(ultimo.payload().motivo()).contains("tentativas se esgotaram");
    assertThat(rabbit.receive(FILA + ".dlq", 10000)).isNotNull();
  }

  @Test
  void mensagemInvalidaVaiParaADlq() {
    MessageProperties propriedades = new MessageProperties();
    propriedades.setContentType(MessageProperties.CONTENT_TYPE_JSON);
    rabbit.send(
        EXCHANGE, FILA, new Message("{nao-json".getBytes(StandardCharsets.UTF_8), propriedades));

    Message naDlq = rabbit.receive(FILA + ".dlq", 10000);
    assertThat(naDlq).isNotNull();
    assertThat(new String(naDlq.getBody(), StandardCharsets.UTF_8)).isEqualTo("{nao-json");
  }

  private Mensagem<ProcessarVideoPayload> comando(String videoId, String objeto) {
    return Mensagem.nova(
        ProcessarVideoPayload.TIPO, videoId, new ProcessarVideoPayload(videoId, "u1", objeto));
  }

  private Mensagem<EventoProcessamentoPayload> proximoEvento() throws Exception {
    Message mensagem = rabbit.receive(EVENTOS, 30000);
    assertThat(mensagem).as("evento em video.eventos").isNotNull();
    return json.readValue(mensagem.getBody(), new TypeReference<>() {});
  }

  private int entradasDoZip(String objetoZip) throws Exception {
    int total = 0;
    try (ZipInputStream zip =
        new ZipInputStream(s3.getObject(r -> r.bucket(BUCKET_ZIPS).key(objetoZip)))) {
      for (ZipEntry entrada = zip.getNextEntry(); entrada != null; entrada = zip.getNextEntry()) {
        assertThat(entrada.getName()).matches("frame_\\d{4}\\.png");
        total++;
      }
    }
    return total;
  }

  private void criarBucket(String bucket) {
    if (s3.listBuckets().buckets().stream().noneMatch(b -> b.name().equals(bucket))) {
      s3.createBucket(r -> r.bucket(bucket));
    }
  }

  private void apagarBucket(String bucket) {
    s3.listObjectsV2Paginator(r -> r.bucket(bucket))
        .contents()
        .forEach(o -> s3.deleteObject(r -> r.bucket(bucket).key(o.key())));
    s3.deleteBucket(r -> r.bucket(bucket));
  }
}
