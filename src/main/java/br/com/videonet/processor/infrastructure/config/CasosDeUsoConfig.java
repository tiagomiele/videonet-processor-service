package br.com.videonet.processor.infrastructure.config;

import br.com.videonet.processor.adapter.ffmpeg.CompactadorZip;
import br.com.videonet.processor.adapter.ffmpeg.ExtratorFramesFfmpeg;
import br.com.videonet.processor.usecase.mensageria.PublicadorEventos;
import br.com.videonet.processor.usecase.mensageria.RegistroMensagensProcessadas;
import br.com.videonet.processor.usecase.processamento.ArmazenamentoArquivos;
import br.com.videonet.processor.usecase.processamento.Compactador;
import br.com.videonet.processor.usecase.processamento.ExtratorFrames;
import br.com.videonet.processor.usecase.processamento.ProcessarVideo;
import br.com.videonet.processor.usecase.processamento.Transacao;
import java.nio.file.Path;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CasosDeUsoConfig {

  @Bean
  ExtratorFrames extratorFrames(
      @Value("${videonet.ffmpeg.executavel}") String executavel,
      @Value("${videonet.ffmpeg.tempo-limite}") Duration tempoLimite,
      @Value("${videonet.ffmpeg.fps}") String fps) {
    return new ExtratorFramesFfmpeg(executavel, tempoLimite, fps);
  }

  @Bean
  Compactador compactador() {
    return new CompactadorZip();
  }

  @Bean
  ProcessarVideo processarVideo(
      ArmazenamentoArquivos armazenamento,
      ExtratorFrames extrator,
      Compactador compactador,
      PublicadorEventos publicador,
      RegistroMensagensProcessadas registro,
      Transacao transacao,
      @Value("${videonet.pasta-trabalho}") Path pastaTrabalho) {
    return new ProcessarVideo(
        armazenamento, extrator, compactador, publicador, registro, transacao, pastaTrabalho);
  }
}
