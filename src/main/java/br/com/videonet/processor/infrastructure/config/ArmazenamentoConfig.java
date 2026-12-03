package br.com.videonet.processor.infrastructure.config;

import br.com.videonet.processor.adapter.armazenamento.ArmazenamentoS3;
import br.com.videonet.processor.usecase.processamento.ArmazenamentoArquivos;
import java.net.URI;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

@Configuration
@EnableConfigurationProperties(ArmazenamentoConfig.Propriedades.class)
public class ArmazenamentoConfig {

  @ConfigurationProperties("videonet.armazenamento")
  public record Propriedades(
      URI url,
      String regiao,
      String accessKey,
      String secretKey,
      String bucketVideos,
      String bucketZips) {}

  @Bean(destroyMethod = "close")
  S3Client s3Client(Propriedades p) {
    return S3Client.builder()
        .endpointOverride(p.url())
        .region(Region.of(p.regiao()))
        .credentialsProvider(
            StaticCredentialsProvider.create(
                AwsBasicCredentials.create(p.accessKey(), p.secretKey())))
        .forcePathStyle(true)
        .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
        .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
        .build();
  }

  @Bean
  ArmazenamentoArquivos armazenamentoArquivos(S3Client s3, Propriedades p) {
    return new ArmazenamentoS3(s3, p.bucketVideos(), p.bucketZips());
  }
}
