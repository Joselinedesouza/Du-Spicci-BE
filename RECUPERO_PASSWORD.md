## Recupero password

Nella schermata Accedi, scegli **Hai dimenticato la password?** e inserisci l'email dell'account. Il link consente di scegliere una nuova password e una conferma, entrambe con il pulsante per mostrarle o nasconderle. Dopo il cambio devi accedere di nuovo: le vecchie sessioni vengono invalidate.

I link durano 30 minuti, funzionano una sola volta e sono sostituiti da una nuova richiesta. Si può generare una nuova email al massimo una volta al minuto per account. La risposta non rivela se un indirizzo è registrato.

### Prova locale (impostazione attuale)

Senza il profilo `mail`, il backend salva il testo delle email nella cartella `.tools/mail-preview` del progetto backend. Non invia messaggi reali. Dopo la richiesta, apri il file più recente e copia nel browser il link contenuto. Usa un'email già registrata nell'app. Questi file contengono link temporanei privati e non devono essere condivisi.

### Invio reale con Gmail

Il mittente predisposto è `joselineds.1999@gmail.com`.

1. Attiva la verifica in due passaggi sull'account Google e crea una **password per le app**: [istruzioni Google](https://support.google.com/accounts/answer/185833?hl=it).
2. Nel file `.env` del backend aggiungi queste impostazioni (il file è escluso da Git):

```properties
MAIL_USERNAME=joselineds.1999@gmail.com
MAIL_FROM=joselineds.1999@gmail.com
MAIL_PASSWORD=INSERISCI_LA_PASSWORD_PER_LE_APP_SENZA_SPAZI
SPRING_PROFILES_ACTIVE=mail
FRONTEND_URL=http://localhost:5173
```

3. Sostituisci il segnaposto con la password per le app e riavvia il backend. Non usare la password normale di Gmail e non incollare quella per le app in chat.

Il profilo `mail` usa `smtp.gmail.com:587`, autenticazione e STARTTLS obbligatorio, con timeout di 5 secondi. Puoi cambiare host e porta tramite `MAIL_HOST` e `MAIL_PORT`. Queste impostazioni sono per lo sviluppo locale: su Render Free usa il profilo `cloud` con Mailjet HTTPS, come descritto sotto.

### Invio online su Render

Il profilo `cloud` usa `MAILJET_API_KEY`, `MAILJET_SECRET_KEY` e `MAIL_FROM`. Quest'ultimo deve corrispondere a un mittente verificato nell'account Mailjet associato alle chiavi. Le credenziali appartengono alla stessa riga Primary in Mailjet; non sono password di Gmail.

Su Render l'indirizzo dei link viene preso automaticamente da `RENDER_EXTERNAL_URL`. La risposta pubblica al recupero resta generica per non rivelare se un indirizzo è registrato. Solo gli account presenti nel database online possono ricevere il recupero; quelli locali non sono trasferiti automaticamente.

Per la diagnosi: richiedi il recupero, apri Render > duspicci-api > Logs e cerca `Recupero password`. I messaggi non contengono email, chiavi o token:

| Indicazione | Controllo da fare |
| --- | --- |
| Account non presente nel database corrente | Usare l'email dell'account creato sul sito online |
| Richiesta ravvicinata | Attendere 60 secondi prima di richiedere un altro invio |
| `MAILJET_CHIAVI_RIFIUTATE HTTP=401` | Ricopiare API Key e Secret Key della stessa riga Primary su Render |
| `MAILJET_ACCESSO_MAILJET_NEGATO HTTP=403` | Controllare attivazione, sospensioni e permessi dell'account Mailjet |
| `MAILJET_LIMITE_MAILJET_RAGGIUNTO HTTP=429` | Controllare i limiti di invio e riprovare successivamente |
| `MAILJET_RICHIESTA_RIFIUTATA` | Controllare il codice del provider, il mittente verificato e le restrizioni di invio |
| `MAILJET_TIMEOUT` o `MAILJET_ERRORE_DI_RETE` | Controllare la raggiungibilità del servizio e riprovare |
| Invio completato dal servizio email | Controllare gli eventi Mailjet: accettazione non significa consegna in casella; verificare anche spam e rifiuti |

Non rigenerare chiavi prima di verificare il codice: potrebbe non essere un problema di credenziali. Il backend ignora gli spazi accidentali all'inizio e alla fine delle chiavi copiate. Non registra mai i messaggi completi di errore del provider, che potrebbero contenere dati privati.

### API

Entrambe le operazioni sono pubbliche e richiedono il token CSRF ottenuto da `GET /api/auth/csrf`.

- `POST /api/auth/forgot-password`: JSON `{ "email": "nome@esempio.it" }`, risposta `202` con messaggio generico. L'elaborazione avviene in una coda limitata; quando piena risponde `429`. Gli errori di consegna vengono segnalati nel log senza email, credenziali o link.
- `POST /api/auth/reset-password`: JSON `{ "token": "TOKEN_DEL_LINK", "password": "NUOVA_PASSWORD" }`, risposta `200`, oppure `400` per link non valido, scaduto o già usato. Password: almeno 12 caratteri e al massimo 72 byte UTF-8.

Il token casuale da 256 bit viaggia nel frammento `#reset-password=...`, non nei parametri inviati con la pagina. PostgreSQL conserva solo il suo hash SHA-256. Il consumo del link e il cambio password avvengono nella stessa transazione, con lock sull'utente per gestire richieste simultanee. La migrazione V3 aggiunge i dati necessari senza cancellare account o budget.
