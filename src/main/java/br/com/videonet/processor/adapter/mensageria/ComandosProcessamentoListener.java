package br.com.videonet.processor.adapter.mensageria;

import br.com.videonet.processor.adapter.web.CorrelationIdFilter;
import br.com.videonet.processor.usecase.mensageria.Mensagem;
import br.com.videonet.processor.usecase.mensageria.ProcessarVideoPayload;
import br.com.videonet.processor.usecase.processamento.ProcessarVideo;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Consome {@code video.processar} (prefetch 1: cada consumidor pega um vídeo por vez). O ack só
 * acontece no fim; as falhas temporárias passam pelo retry do listener e, esgotadas as tentativas,
 * o {@link RecuperadorComandos} publica a falha e manda a mensagem para a DLQ.
 */
@Component
public class ComandosProcessamentoListener {

  static final String METRICA = "videonet.processamento";
  private static final Duration DURACAO_MAXIMA_ESPERADA = Duration.ofMinutes(15);

  private static final Logger LOG = LoggerFactory.getLogger(ComandosProcessamentoListener.class);

  private final ProcessarVideo processarVideo;
  private final MeterRegistry metricas;

  public ComandosProcessamentoListener(ProcessarVideo processarVideo, MeterRegistry metricas) {
    this.processarVideo = processarVideo;
    this.metricas = metricas;
  }

  @RabbitListener(
      queues = "${videonet.mensageria.fila-processar}",
      concurrency = "${videonet.mensageria.consumidores}")
  public void receber(Mensagem<ProcessarVideoPayload> comando) {
    MDC.put(CorrelationIdFilter.MDC_KEY, comando.correlationId());
    Timer.Sample amostra = Timer.start(metricas);
    String resultado = "erro";
    try {
      LOG.info(
          "Processando o vídeo {} (messageId={})",
          comando.payload().videoId(),
          comando.messageId());
      resultado = processarVideo.executar(comando).name().toLowerCase(Locale.ROOT);
      LOG.info("Vídeo {}: {}", comando.payload().videoId(), resultado);
    } finally {
      amostra.stop(
          Timer.builder(METRICA)
              .description("Duração do processamento de cada comando video.processar")
              .tag("resultado", resultado)
              .publishPercentileHistogram()
              // O padrão do Micrometer para no bucket de 30 s; o ffmpeg pode levar até o
              // FFMPEG_TIMEOUT.
              .maximumExpectedValue(DURACAO_MAXIMA_ESPERADA)
              .register(metricas));
      MDC.remove(CorrelationIdFilter.MDC_KEY);
    }
  }
}
