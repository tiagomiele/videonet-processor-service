package br.com.videonet.processor.adapter.persistencia;

import br.com.videonet.processor.usecase.mensageria.RegistroMensagensProcessadas;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class RegistroMensagensProcessadasJdbc implements RegistroMensagensProcessadas {

  private final JdbcTemplate jdbc;

  public RegistroMensagensProcessadasJdbc(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public boolean jaProcessada(String messageId) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "select exists (select 1 from mensagens_processadas where message_id = ?)",
            Boolean.class,
            messageId));
  }

  /**
   * Com duas réplicas recebendo a mesma mensagem, o segundo insert espera o primeiro terminar: se
   * ele confirmou, nada é inserido; se desfez, a segunda réplica segue.
   */
  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public boolean registrarSeNova(String messageId) {
    return jdbc.update(
            "insert into mensagens_processadas (message_id, processada_em) values (?, now())"
                + " on conflict (message_id) do nothing",
            messageId)
        == 1;
  }
}
