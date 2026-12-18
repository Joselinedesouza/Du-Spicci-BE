# Backend online senza il PC acceso

Configurazione preparata per Render Free (Java e interfaccia React), Neon Free (PostgreSQL) e Mailjet Free (email di recupero). Il backend resta Spring Boot; la futura app React Native userà le sue API HTTPS.

## Interfaccia web nello stesso servizio

Apri https://duspicci-api.onrender.com per usare l'interfaccia. Il Dockerfile compila React dal repository pubblico `Joselinedesouza/Du-Spicci-FE`, al commit indicato da `FRONTEND_REF`, e inserisce il risultato nell'applicazione Spring Boot. A runtime non serve Node e non viene creato un secondo servizio Render.

Frontend e API hanno lo stesso indirizzo: i cookie di sessione e il token CSRF continuano a funzionare senza cookie di terze parti. Sono pubblici soltanto la pagina iniziale, i file dell'interfaccia e gli endpoint pubblici di autenticazione; le API dei dati richiedono l'accesso.

Per aggiornare l'interfaccia: pubblica le modifiche nel repository frontend, aggiorna `FRONTEND_REF` nel Dockerfile del backend al nuovo commit e pubblica il backend. Questo avvia il deploy automatico con la versione scelta. Un commit solo nel frontend non modifica la versione online finché non viene aggiornato questo riferimento.

I file sono pronti, ma non creano account e non pubblicano il servizio da soli. La pubblicazione richiede che questi file siano presenti nel repository GitHub del backend.

## 1. Database su Neon

Registrati su https://neon.com e scegli **Free**, senza aggiungere una carta. Crea un progetto `duspicci`, preferibilmente nella regione di Francoforte, e apri **Connect**.

Conserva host, database, utente e password nella configurazione privata di Render. Non inserirli nei file GitHub e non incollarli in chat.

Per Java, `DB_URL` deve essere un indirizzo JDBC, senza credenziali incorporate:

```text
jdbc:postgresql://HOST_NEON/NOME_DATABASE?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory
```

Sostituisci host e database con quelli forniti da Neon. Puoi usare l'endpoint diretto; l'app limita a tre le connessioni. `DB_USER` e `DB_PASSWORD` sono variabili separate. Al primo avvio Flyway crea automaticamente le tabelle nel database nuovo. I dati del PC non vengono trasferiti automaticamente.

## 2. Email di recupero

Render Free blocca le porte SMTP: il profilo Gmail usato in locale non basta online. Questa configurazione usa invece le API HTTPS di Mailjet.

Registrati su https://www.mailjet.com con il piano **Free**. Verifica l'indirizzo mittente seguendo l'email ricevuta, poi recupera API key e secret key nelle impostazioni del servizio. Inseriscile solo in Render, mai nel repository. L'invio reale dipende anche dalla verifica del mittente e dall'abilitazione dell'account Mailjet.

## 3. Backend su Render

Registrati su https://render.com, collega GitHub e scegli **New > Blueprint**, indicando il repository `Du-Spicci-BE` con il file `render.yaml` aggiornato. Controlla che il servizio `duspicci-api` usi **Free**, senza selezionare piani a pagamento. Non creare un database PostgreSQL gratuito su Render: quello gratuito scade dopo 30 giorni; qui usiamo Neon.

Inserisci le variabili richieste:

| Variabile | Valore |
| --- | --- |
| `SPRING_PROFILES_ACTIVE` | `cloud` (già nel file) |
| `DB_URL` | URL JDBC di Neon descritto sopra |
| `DB_USER` | Utente Neon |
| `DB_PASSWORD` | Password Neon |
| `MAIL_FROM` | Indirizzo verificato su Mailjet |
| `MAILJET_API_KEY` | API key Mailjet |
| `MAILJET_SECRET_KEY` | Secret key Mailjet |

Per i link di recupero password il profilo cloud usa automaticamente `RENDER_EXTERNAL_URL`, fornito da Render. Un vecchio `FRONTEND_URL` impostato a localhost non viene usato quando è presente l'indirizzo Render. Fuori da Render, imposta `FRONTEND_URL` all'indirizzo HTTPS dell'applicazione. Per la futura app servirà anche verificare il flusso di apertura dei link e delle sessioni sul telefono.

Al termine Render fornisce un indirizzo simile a `https://duspicci-api-....onrender.com`. Usa quello realmente assegnato, non questo esempio. Aprendo `/api/health` deve comparire `{"status":"UP"}`. Il controllo interroga anche PostgreSQL.

I successivi aggiornamenti al branch `main` attivano una nuova build del backend. La build dell'APK è una fase separata e non è configurata da questo file.

## Limiti del gratuito

Render sospende il backend dopo 15 minuti senza richieste: al primo accesso successivo può essere necessario attendere circa un minuto. Non salvare file importanti sul disco del container: non è persistente. Le tabelle rimangono su Neon anche quando il backend si sospende.

I piani hanno quote di traffico, memoria, calcolo e invio email. Non aggiungere una carta o attivare upgrade per superarli: al raggiungimento dei limiti il servizio può fermarsi. Non ci sono garanzie di disponibilità o che le condizioni rimangano identiche in futuro.

Fonti: https://render.com/docs/free, https://render.com/articles/can-i-send-email-over-smtp-from-render, https://neon.com/pricing, https://www.mailjet.com/pricing/.

## Verifiche eseguite prima della pubblicazione

- 35 test del backend superati su PostgreSQL.
- Immagine Docker costruita con Java 21.
- L'invio Mailjet è verificato con risposte simulate; la consegna reale richiede le chiavi e il mittente verificato.

Il progetto locale continua a usare le impostazioni precedenti: il profilo cloud si attiva solo impostando `SPRING_PROFILES_ACTIVE=cloud`.
