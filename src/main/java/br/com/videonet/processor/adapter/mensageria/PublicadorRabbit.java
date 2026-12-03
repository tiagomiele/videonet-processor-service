package br.com.videonet.processor.adapter.mensageria;

import br.com.videonet.processor.usecase.mensageria.EventoProcessamentoPayload;
import br.com.videonet.processor.usecase.mensageria.FalhaPublicacaoException;
import br.com.videonet.processor.usecase.mensageria.Mensagem;
import br.com.videonet.processor.usecase.mensageria.PublicadorEventos;
import java.time.Duration;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

/** Publica eventos persistentes e espera o publisher confirm do RabbitMQ. */
public class PublicadorRabbit implements PublicadorEventos {

  private final RabbitTemplate rabbit;
  private final String exchange;
  private final String routingKey;
  private final Duration esperaConfirmacao;

  public PublicadorRabbit(
      RabbitTemplate rabbit, String exchange, String routingKey, Duration esperaConfirmacao) {
    this.rabbit = rabbit;
    this.exchange = exchange;
    this.routingKey = routingKey;
    this.esperaConfirmacao = esperaConfirmacao;
  }

  @Override
  public void publicar(Mensagem<EventoProcessamentoPayload> evento) {
    try {
      rabbit.invoke(
          operacoes -> {
            operacoes.convertAndSend(
                exchange,
                routingKey,
                evento,
                amqp -> {
                  amqp.getMessageProperties().setMessageId(evento.messageId());
                  amqp.getMessageProperties().setCorrelationId(evento.correlationId());
                  amqp.getMessageProperties().setType(evento.tipo());
                  return amqp;
                });
            operacoes.waitForConfirmsOrDie(esperaConfirmacao.toMillis());
            return null;
          });
    } catch (AmqpException e) {
      throw new FalhaPublicacaoException("o RabbitMQ não confirmou " + evento.tipo(), e);
    }
  }
}
