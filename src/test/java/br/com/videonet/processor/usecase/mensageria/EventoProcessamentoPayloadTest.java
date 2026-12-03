package br.com.videonet.processor.usecase.mensageria;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class EventoProcessamentoPayloadTest {

  @Test
  void fabricasPreenchemSoOsCamposDoTipo() {
    assertThat(EventoProcessamentoPayload.iniciado("v"))
        .isEqualTo(new EventoProcessamentoPayload("v", null, null, null));
    assertThat(EventoProcessamentoPayload.concluido("v", "zips/u/v.zip", 4))
        .isEqualTo(new EventoProcessamentoPayload("v", "zips/u/v.zip", 4, null));
  }

  @Test
  void motivoVazioGanhaTextoPadraoELongoECortado() {
    assertThat(EventoProcessamentoPayload.falhou("v", " ").motivo())
        .isEqualTo("falha no processamento");
    assertThat(EventoProcessamentoPayload.falhou("v", null).motivo())
        .isEqualTo("falha no processamento");
    String motivo = EventoProcessamentoPayload.falhou("v", "x".repeat(800)).motivo();
    assertThat(motivo).hasSize(EventoProcessamentoPayload.TAMANHO_MAXIMO_MOTIVO).endsWith("...");
  }
}
