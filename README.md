# DU' SPICCI — Backend

Spring Boot 4.1.2, Java 21, PostgreSQL, Spring Security e Flyway.

## Avvio

Apri Docker Desktop, poi dalla cartella del backend:

```powershell
docker compose up -d
.\maven.ps1 spring-boot:run
```

Oppure esegui `DuSpicciApplication` da IntelliJ, con la cartella del progetto come working directory.
Usa una sola istanza del backend alla volta: se è già in esecuzione da IntelliJ,
non avviarlo contemporaneamente dal terminale sulla porta 8080.

Le credenziali PostgreSQL locali sono lette dal file `.env`, ignorato da Git.
Se manca, copia `.env.example` in `.env` e scegli la password prima di creare il database.
Cambiare `.env` dopo l'inizializzazione non cambia automaticamente la password nel database esistente.
Java e la cache Maven sono locali al progetto e ignorati da Git.

## Funzionalità implementate

- Registrazione, login JSON, logout e profilo dell'utente.
- Password con hash BCrypt e sessioni protette tramite cookie e token CSRF.
- Ruoli USER e ADMIN; la registrazione assegna solo USER.
- Categorie iniziali, budget e limiti mensili.
- Inserimento, modifica, eliminazione e ricerca delle spese.
- Versamenti e prelievi del salvadanaio, con controllo del saldo anche per richieste concorrenti.
- Riepilogo del mese, categorie e andamento delle spese giornaliere.
- Separazione dei dati tra utenti e controllo delle modifiche contemporanee.

Non viene più creato l'utente predefinito `user`: occorre registrare un account tramite API.
Il browser non mostra una pagina di login Spring; il login è ora un endpoint JSON.
Il frontend React è collegato alle API e si avvia dalla cartella Du'Spicci-FE con npm run dev.

Per tutti gli endpoint, le regole e gli esempi consultare [API.md](API.md).

## Test

```powershell
.\maven.ps1 -B -ntp test
```

I test standard usano H2 con la stessa migrazione dello schema; l'applicazione normale usa PostgreSQL.
Per i test su PostgreSQL predisporre un database separato `duspicci_test`, poi eseguire:

```powershell
.\maven.ps1 -B -ntp '-Dspring.profiles.active=postgres-test' test
```

Il database di test resta separato da `duspicci` e contiene solo dati di prova.
La migrazione iniziale è `src/main/resources/db/migration/V1__initial_schema.sql`.
Non modificare una migrazione già applicata: per i successivi cambiamenti creare V2, V3, ecc.

## Organizzazione

| Package | Contenuto |
| --- | --- |
| `config` | Configurazione sicurezza, sessioni, CSRF e CORS |
| `controller` | Endpoint REST di autenticazione e budget |
| `dto` | Richieste e risposte JSON, con validazione |
| `entity` | AppUser, Role, Category, MonthlyBudget, Expense, SavingMovement |
| `exception` | Errori applicativi e risposte HTTP |
| `repository` | Accesso al database e query filtrate per utente |
| `security` | Identità autenticata e caricamento dell'utente |
| `service` | Registrazione e logica di budget, spese e salvadanaio |

Prima di una pubblicazione mancano ancora verifica email,
limitazione dei tentativi di accesso e configurazione di HTTPS/ambiente di produzione.


Budget abituali e ricorrenze: la migrazione V2 conserva i dati esistenti. Dettagli in API.md e nel README del frontend.

## Recupero password e visibilita

I campi password hanno il pulsante per mostrarle o nasconderle. Dalla schermata Accedi puoi richiedere un link di recupero. In locale le email vengono salvate in .tools/mail-preview del backend. Per attivare Gmail consulta RECUPERO_PASSWORD.md nella cartella backend. Riavvia il backend per applicare la migrazione V3.

## Categorie personali

La sezione Categorie permette di aggiungere, rinominare, cambiare colore e limite abituale, oppure eliminare le proprie categorie. Ogni nuovo account parte con una sola categoria di esempio modificabile. Le categorie gia usate vengono conservate dalla migrazione V4. Per eliminare una categoria con spese o ricorrenze, scegli la destinazione del trasferimento. La guida completa si trova nel file CATEGORIE.md del backend. Riavvia il backend e aggiorna la pagina per attivare la modifica.

## Spese condivise

La sezione Spese condivise permette di scegliere il nickname, invitare altri utenti e accettare gli inviti. Ogni coppia ha un registro con quote modificabili, saldo e rimborsi parziali. Il budget personale diminuisce quando paghi e aumenta quando ricevi un rimborso; non duplicare queste voci nelle spese personali. Per uso, API e regole consulta SPESE_CONDIVISE.md nel backend. Riavvia il backend per applicare la migrazione V5 e aggiorna il frontend.
