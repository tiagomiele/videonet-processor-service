package br.com.videonet.processor.domain.processamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class ComandoProcessamentoTest {

  @Test
  void montaAChaveDoZipEAExtensao() {
    ComandoProcessamento comando = new ComandoProcessamento("v1", "u1", "videos/u1/v1.MP4");

    assertThat(comando.objetoZip()).isEqualTo("zips/u1/v1.zip");
    assertThat(comando.extensaoVideo()).isEqualTo(".mp4");
  }

  @Test
  void extensaoAusenteOuEstranhaFicaVazia() {
    assertThat(new ComandoProcessamento("v", "u", "videos/u/v").extensaoVideo()).isEmpty();
    assertThat(new ComandoProcessamento("v", "u", "videos/u/.oculto").extensaoVideo()).isEmpty();
    assertThat(new ComandoProcessamento("v", "u", "videos/u/v.m p4").extensaoVideo()).isEmpty();
  }

  @Test
  void exigeCamposESemBarraNosIds() {
    assertThatThrownBy(() -> new ComandoProcessamento(" ", "u", "o"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("videoId");
    assertThatThrownBy(() -> new ComandoProcessamento("v", null, "o"))
        .hasMessageContaining("usuarioId");
    assertThatThrownBy(() -> new ComandoProcessamento("v", "u", ""))
        .hasMessageContaining("objetoVideo");
    assertThatThrownBy(() -> new ComandoProcessamento("v", "../u", "o"))
        .hasMessageContaining("'/'");
    assertThatThrownBy(() -> new ComandoProcessamento("a/b", "u", "o")).hasMessageContaining("'/'");
  }
}
