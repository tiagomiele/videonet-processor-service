package br.com.videonet.processor.usecase.mensageria;

/** Idempotência do consumidor pelo {@code messageId}. */
public interface RegistroMensagensProcessadas {

  boolean jaProcessada(String messageId);

  /**
   * Registra a mensagem dentro da transação corrente.
   *
   * @return {@code false} se ela já tinha sido registrada (mensagem repetida)
   */
  boolean registrarSeNova(String messageId);
}
