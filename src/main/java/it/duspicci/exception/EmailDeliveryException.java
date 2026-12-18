package it.duspicci.exception;

/** Contiene soltanto codici diagnostici sicuri, mai il contenuto restituito dal provider. */
public class EmailDeliveryException extends IllegalStateException {
    public enum Reason {
        CONFIGURAZIONE_MANCANTE,
        CHIAVI_RIFIUTATE,
        ACCESSO_MAILJET_NEGATO,
        LIMITE_MAILJET_RAGGIUNTO,
        RICHIESTA_RIFIUTATA,
        RISPOSTA_NON_VALIDA,
        TIMEOUT,
        ERRORE_DI_RETE,
        INVIO_INTERROTTO
    }

    public EmailDeliveryException(Reason reason) {
        this(reason, 0, "");
    }

    public EmailDeliveryException(Reason reason, int httpStatus, String providerCode) {
        super(
                "MAILJET_"
                        + reason.name()
                        + (httpStatus > 0 ? " HTTP=" + httpStatus : "")
                        + (providerCode.matches("[a-zA-Z0-9_-]{1,40}")
                                ? " codice=" + providerCode
                                : ""));
    }
}
