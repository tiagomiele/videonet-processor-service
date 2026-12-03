package br.com.videonet.processor.usecase.mensageria;

/**
 * Publica em {@code video.eventos} e só retorna depois da confirmação do broker; sem confirmação,
 * lança {@link FalhaPublicacaoException}.
 */
public interface PublicadorEventos {

  void publicar(Mensagem<EventoProcessamentoPayload> evento);
}
