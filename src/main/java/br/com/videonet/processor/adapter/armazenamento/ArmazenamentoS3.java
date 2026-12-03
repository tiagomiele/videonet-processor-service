package br.com.videonet.processor.adapter.armazenamento;

import br.com.videonet.processor.domain.processamento.VideoInvalidoException;
import br.com.videonet.processor.usecase.processamento.ArmazenamentoArquivos;
import java.nio.file.Path;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.core.sync.ResponseTransformer;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;

/** MinIO pela API S3 (o mesmo código funciona no S3 da AWS). */
public class ArmazenamentoS3 implements ArmazenamentoArquivos {

  private final S3Client s3;
  private final String bucketVideos;
  private final String bucketZips;

  public ArmazenamentoS3(S3Client s3, String bucketVideos, String bucketZips) {
    this.s3 = s3;
    this.bucketVideos = bucketVideos;
    this.bucketZips = bucketZips;
  }

  @Override
  public void baixarVideo(String objetoVideo, Path destino) {
    try {
      s3.getObject(
          r -> r.bucket(bucketVideos).key(objetoVideo), ResponseTransformer.toFile(destino));
    } catch (NoSuchKeyException e) {
      throw new VideoInvalidoException("o arquivo do vídeo não foi encontrado no armazenamento");
    }
  }

  @Override
  public void enviarZip(String objetoZip, Path zip) {
    s3.putObject(
        r -> r.bucket(bucketZips).key(objetoZip).contentType("application/zip"),
        RequestBody.fromFile(zip));
  }
}
