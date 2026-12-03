package br.com.videonet.processor.adapter.mensageria;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import br.com.videonet.processor.usecase.mensageria.Mensagem;
import br.com.videonet.processor.usecase.mensageria.ProcessarVideoPayload;
import br.com.videonet.processor.usecase.processamento.ProcessarVideo;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.retry.MessageRecoverer;

class RecuperadorComandosTest {

  private final ObjectMapper json = new ObjectMapper().registerModule(new JavaTimeModule());
  private final ProcessarVideo processar = mock(ProcessarVideo.class);
  private final MessageRecoverer rejeitar = mock(MessageRecoverer.class);
  private final RecuperadorComandos recuperador =
      new RecuperadorComandos(json, processar, rejeitar);
  private final RuntimeException causa = new IllegalStateException("MinIO fora do ar");

  @Test
  void publicaAFalhaEMandaParaADlq() throws Exception {
    Message mensagem = mensagem(Mensagem.nova("video.processar", "v1", payload("v1")));

    recuperador.recover(mensagem, causa);

    verify(processar).publicarFalha(any(), eq(RecuperadorComandos.MOTIVO));
    verify(rejeitar).recover(mensagem, causa);
  }

  @Test
  void jsonInvalidoOuSemVideoIdSoVaiParaADlq() throws Exception {
    Message invalida =
        new Message("{nao-json".getBytes(StandardCharsets.UTF_8), new MessageProperties());
    Message semVideo = mensagem(Mensagem.nova("video.processar", "c", payload(" ")));

    recuperador.recover(invalida, causa);
    recuperador.recover(semVideo, causa);

    verify(processar, never()).publicarFalha(any(), any());
    verify(rejeitar).recover(invalida, causa);
    verify(rejeitar).recover(semVideo, causa);
  }

  @Test
  void falhaAoPublicarNaoImpedeADlq() throws Exception {
    Message mensagem = mensagem(Mensagem.nova("video.processar", "v1", payload("v1")));
    doThrow(new IllegalStateException("RabbitMQ fora do ar"))
        .when(processar)
        .publicarFalha(any(), any());

    recuperador.recover(mensagem, causa);

    verify(rejeitar).recover(mensagem, causa);
  }

  private static ProcessarVideoPayload payload(String videoId) {
    return new ProcessarVideoPayload(videoId, "u1", "videos/u1/v1.mp4");
  }

  private Message mensagem(Mensagem<ProcessarVideoPayload> comando) throws Exception {
    return new Message(json.writeValueAsBytes(comando), new MessageProperties());
  }
}
