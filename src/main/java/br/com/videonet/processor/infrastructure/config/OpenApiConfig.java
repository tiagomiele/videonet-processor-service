package br.com.videonet.processor.infrastructure.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

  @Bean
  OpenAPI openApi(@Value("${spring.application.name}") String nome) {
    return new OpenAPI()
        .info(
            new Info()
                .title("VideoNet Processor Service")
                .description(
                    "Worker que extrai os frames do vídeo com ffmpeg, gera o ZIP e publica o"
                        + " resultado da Saga.")
                .version("0.1.0")
                .summary(nome));
  }
}
