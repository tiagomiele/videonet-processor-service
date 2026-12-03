package br.com.videonet.processor.adapter.mensageria;

import br.com.videonet.processor.usecase.mensageria.Mensagem;
import br.com.videonet.processor.usecase.mensageria.ProcessarVideoPayload;
import br.com.videonet.processor.usecase.processamento.ProcessarVideo;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.retry.MessageRecoverer;
import org.springframework.amqp.rabbit.retry.RejectAndDontRequeueRecoverer;

/**
 * Chamado quando as tentativas do listener se esgotam: publica {@code video.processamento.falhou}
 * (para o vídeo não ficar parado em {@code PROCESSANDO}) e rejeita a mensagem, que vai para a DLQ.
 */
public class RecuperadorComandos implements MessageRecoverer {

  static final String MOTIVO =
      "falha temporária no processamento; as tentativas se esgotaram, tente enviar de novo";

  private static final Logger LOG = LoggerFactory.getLogger(RecuperadorComandos.class);

  private final ObjectMapper json;
  private final ProcessarVideo processarVideo;
  private final MessageRecoverer rejeitar;

  public RecuperadorComandos(ObjectMapper json, ProcessarVideo processarVideo) {
    this(json, processarVideo, new RejectAndDontRequeueRecoverer());
  }

  RecuperadorComandos(ObjectMapper json, ProcessarVideo processarVideo, MessageRecoverer rejeitar) {
    this.json = json;
    this.processarVideo = processarVideo;
    this.rejeitar = rejeitar;
  }

  @Override
  public void recover(Message mensagem, Throwable causa) {
    try {
      Mensagem<ProcessarVideoPayload> comando =
          json.readValue(mensagem.getBody(), new TypeReference<>() {});
      if (comando.payload().videoId() != null && !comando.payload().videoId().isBlank()) {
        processarVideo.publicarFalha(comando, MOTIVO);
      }
    } catch (IOException | RuntimeException e) {
      LOG.warn("Não foi possível publicar a falha do comando antes da DLQ: {}", e.toString());
    }
    rejeitar.recover(mensagem, causa);
  }
}
