# DU' SPICCI — API backend, primo blocco

Base locale: `http://localhost:8080`. Tutte le richieste e risposte applicative usano JSON.
Le date hanno formato `YYYY-MM-DD`, i mesi `YYYY-MM`, gli importi sono interi in centesimi:
`1250` significa 12,50 €. Sono rifiutati importi decimali, negativi dove non previsti e campi JSON sconosciuti.

## Accesso e sessione

1. `GET /api/auth/csrf`: restituisce `headerName` e `token`, creando una sessione anonima.
2. `POST /api/auth/register`: crea un account; non effettua automaticamente il login.
3. `POST /api/auth/login`: autentica l'account e imposta la sessione.
4. Dopo il login richiedere di nuovo `GET /api/auth/csrf`: il token precedente viene invalidato.
5. Per ogni POST, PUT o DELETE inviare il token nell'header restituito, normalmente `X-CSRF-TOKEN`.
6. `GET /api/auth/me`: legge il profilo dell'utente autenticato.
7. `POST /api/auth/logout`: invalida la sessione e restituisce 204. Per un nuovo login ottenere un nuovo token.

Con React usare `credentials: 'include'` in ogni fetch, compresa la richiesta iniziale del token.
I cookie sono HttpOnly, SameSite=Lax, con scadenza della sessione dopo 30 minuti di inattività.
In sviluppo sono accettate le origini `http://localhost:5173` e `http://127.0.0.1:5173`.
Usare lo stesso hostname per frontend e backend: `localhost` con `localhost`, oppure `127.0.0.1` con `127.0.0.1`.

Registrazione:

```json
{
  "email": "nome@example.com",
  "password": "una-password-personale-lunga",
  "displayName": "Nome"
}
```

Login:

```json
{
  "email": "nome@example.com",
  "password": "una-password-personale-lunga"
}
```

La password richiede almeno 12 caratteri e al massimo 72 byte UTF-8. Viene salvato soltanto l'hash BCrypt.
L'email è normalizzata in minuscolo ed è univoca. Il ruolo alla registrazione è sempre USER;
il client non può scegliere ADMIN. Non sono creati account o password di prova predefiniti.
Il vecchio accesso `user` con password generata da Spring non è più utilizzato.

## Endpoint dell'applicazione

Tutti gli endpoint seguenti richiedono il login. L'identità è ricavata dalla sessione:
non inviare mai `userId` nel corpo o nella query.

| Metodo | Percorso | Comportamento |
| --- | --- | --- |
| GET | `/api/categories` | Le proprie categorie modificabili, limiti abituali, colori e versioni |
| GET | `/api/budgets/{month}` | Budget del mese; se assente, importo 0 e version null |
| PUT | `/api/budgets/{month}` | Crea o aggiorna budget e limiti per categoria |
| GET | `/api/summary?month=2026-11` | Budget, spese, netto salvadanaio, disponibile, saldo totale, spese per categoria e per giorno |
| GET | `/api/expenses?month=2026-11` | Spese del mese, paginate |
| GET | `/api/expenses/{id}` | Dettaglio di una propria spesa |
| POST | `/api/expenses` | Crea una spesa, restituisce 201 e Location |
| PUT | `/api/expenses/{id}` | Aggiorna una spesa controllandone la versione |
| DELETE | `/api/expenses/{id}?version=0` | Elimina una spesa controllandone la versione; risposta 204 |
| GET | `/api/savings/balance` | Saldo totale del salvadanaio |
| GET | `/api/savings` | Storico dei versamenti e prelievi, paginato |
| POST | `/api/savings` | Registra un versamento o prelievo |

La lista delle spese supporta anche `categoryId`, `search`, `page` e `size`.
La ricerca verifica la presenza del testo nella descrizione senza distinguere maiuscole/minuscole;
i caratteri `%` e `_` sono cercati come testo letterale.
Le spese sono ordinate per data decrescente; lo storico del salvadanaio per ordine di inserimento decrescente.
`page` parte da 0, `size` da 1 a 100, con valore predefinito 50.
Le liste paginate contengono `items`, `page`, `size`, `totalElements`, `totalPages`.

### Budget e versioni

Prima creazione:

```json
{
  "amountCents": 220000,
  "limits": { "ID_RESTITUITO_DA_GET_CATEGORIES": 35000 }
}
```

Gli aggiornamenti richiedono anche `version`, copiato dall'ultima risposta GET/PUT.
Una versione mancante o superata restituisce 409. Lo stesso controllo vale per modifica/eliminazione delle spese.
La PUT sostituisce tutti i limiti personalizzati: le categorie omesse usano il limite suggerito del catalogo.
I limiti sono riferimenti e non sottraggono denaro al budget.

### Spesa

```json
{
  "categoryId": "ID_RESTITUITO_DA_GET_CATEGORIES",
  "amountCents": 2450,
  "date": "2026-11-18",
  "note": "Spesa per la settimana"
}
```

L'aggiornamento usa lo stesso corpo aggiungendo `version`.
Le spese possono superare il budget: il disponibile diventa negativo, come nel prototipo.

### Salvadanaio

```json
{
  "type": "DEPOSIT",
  "amountCents": 5000,
  "date": "2026-11-18",
  "note": "Un piccolo passo"
}
```

Usare `WITHDRAWAL` per un prelievo. L'importo della richiesta è sempre positivo.
Un versamento non può superare il disponibile del mese della data selezionata;
un prelievo non può superare il saldo complessivo corrente del salvadanaio.
Gli importi delle risposte sono positivi con un campo `type` che indica il movimento.
Nel database i prelievi sono memorizzati con segno negativo.
I movimenti sono immutabili: in questo blocco non sono previsti modifica o eliminazione.
Le date indicano il mese contabile; il saldo disponibile è valutato al momento dell'inserimento.
Un movimento retrodatato non ricalcola l'autorizzazione dei movimenti precedentemente inseriti.

`Disponibile del mese = budget − uscite personali e condivise − versamenti del mese + prelievi del mese + rimborsi condivisi ricevuti`.
Il saldo totale del salvadanaio comprende tutti i mesi.
Le scritture dello stesso utente sono serializzate con un lock sul database,
per impedire che due prelievi contemporanei superino il saldo.

## Errori

| Stato | Significato |
| --- | --- |
| 400 | Dati non validi, campi sconosciuti, importi non interi, categorie/date/formati non validi |
| 401 | Credenziali errate o sessione assente/scaduta |
| 403 | Token CSRF mancante/scaduto, origine CORS non ammessa o permessi insufficienti |
| 404 | Spesa inesistente o appartenente a un altro utente |
| 409 | Email duplicata, dati modificati in un'altra finestra o saldo insufficiente |

Gli errori applicativi restituiscono `application/problem+json`, con `status`, `title`, `detail`;
gli errori di validazione includono anche `errors` con i nomi dei campi.

## Database e test

Flyway applica `V1__initial_schema.sql` e crea utenti, categorie, budget, limiti, spese e movimenti.
L'applicazione normale usa PostgreSQL e verifica lo schema tramite Hibernate `validate`.
I test predefiniti usano H2 e applicano la stessa migrazione.
Il profilo `postgres-test` esegue i test sul database separato `duspicci_test`, non su `duspicci`.

```powershell
.\maven.ps1 -B -ntp test
.\maven.ps1 -B -ntp '-Dspring.profiles.active=postgres-test' test
```

I test coprono autenticazione, CSRF, rotazione/invalida della sessione, separazione account,
validazione, calcoli, versioni e due prelievi concorrenti. I test PostgreSQL inseriscono
account con email casuali esclusivamente nel database di test.

## Confini di questo blocco

Il frontend React usa questi endpoint per accesso, budget, spese e salvadanaio. Non sono inclusi verifica email,
gestione amministratori, import/export del vecchio formato e limitazione dei tentativi di accesso.
Per pubblicare occorrerà configurare HTTPS, `SESSION_COOKIE_SECURE=true`, origini CORS effettive,
credenziali e protezioni operative. Le sessioni sono in memoria e terminano al riavvio del backend.

Riferimenti: [sessioni Spring Security](https://docs.spring.io/spring-security/reference/servlet/authentication/session-management.html)
e [protezione CSRF](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html).


## Budget abituali e ricorrenze — secondo blocco

### Budget di base

La PUT `/api/budgets/{month}` supporta questi campi aggiuntivi:

| Campo | Significato |
| --- | --- |
| `applyToFutureMonths` | Se true, salva anche il budget abituale da quel mese in poi |
| `defaultStartMonth` | Valore copiato dall'ultima GET del budget; null/omesso se non esiste una base |
| `defaultVersion` | Versione del budget abituale copiata dalla GET; null/omessa se non esiste |

Le GET e PUT del budget restituiscono anche `inherited`, `defaultStartMonth` e `defaultVersion`.
`inherited=true` indica che il mese usa il budget abituale e non ha una personalizzazione.
La proprietà `version` continua a riferirsi alla sola personalizzazione mensile.

Il budget abituale comprende importo e limiti. Le personalizzazioni mensili hanno precedenza.
Una modifica della base vale dal mese selezionato in poi e sostituisce eventuali cambiamenti
di base programmati più avanti, conservando le personalizzazioni mensili.
Le basi precedenti al mese selezionato restano disponibili per lo storico.

### Conversione di una spesa

POST e PUT delle spese accettano il booleano facoltativo `recurring`.
Se true su una spesa singola, questa diventa la prima mensilità della ricorrenza.
La sua data definisce mese di inizio e giorno mensile, senza creare un altro movimento nel primo mese.

Le risposte delle spese includono:

- `recurringExpenseId`: identificativo della regola, oppure null per una spesa singola;
- `recurringEdited`: true se questa specifica mensilità è stata personalizzata.

La PUT su una mensilità ricorrente crea un'eccezione solo per quel mese; non modifica la regola.
Il movimento può cambiare giorno ma deve restare nello stesso mese.
La DELETE memorizza che quella mensilità è stata saltata e impedisce la ricreazione automatica.
Inviare `recurring=false` o ometterlo su una mensilità già ricorrente non interrompe la regola:
per interromperla si usa l'endpoint dedicato qui sotto.

### Gestione delle regole

| Metodo | Endpoint | Funzione |
| --- | --- | --- |
| GET | `/api/recurring-expenses?month=2026-11` | Regole del proprio account applicabili al mese, attive e interrotte |
| POST | `/api/recurring-expenses` | Crea una regola e la prima mensilità |
| PUT | `/api/recurring-expenses/{id}` | Cambia la regola dal mese indicato in poi |

Esempio di creazione:

```json
{
  "effectiveMonth": "2026-11",
  "categoryId": "ID_RESTITUITO_DA_GET_CATEGORIES",
  "amountCents": 65000,
  "note": "Affitto",
  "dayOfMonth": 1,
  "active": true
}
```

Per aggiornare, aggiungere `version`, copiata dalla risposta della regola.
`active=false` interrompe la ricorrenza; `active=true` la riattiva.
Le modifiche hanno effetto da `effectiveMonth` in poi e sostituiscono le impostazioni future
della stessa regola. Le impostazioni dei mesi precedenti restano inalterate.
Le eccezioni mensili e le mensilità eliminate mantengono la precedenza.

Le regole sono sempre filtrate per l'utente autenticato; un identificativo di un altro account dà 404.
Rimangono necessari cookie di sessione e token CSRF per le richieste di modifica.

### Proiezione mensile e concorrenza

Aprire l'elenco delle spese o il riepilogo di un mese aggiorna la sua proiezione delle ricorrenze.
Non serve un processo pianificato e una riapertura non crea doppioni.
Il vincolo univoco `(recurring_expense_id, recurring_month)` e il lock sulle scritture dello stesso utente
garantiscono una sola mensilità anche quando elenco e riepilogo vengono richiesti contemporaneamente.
I movimenti così generati partecipano ai totali, ai grafici e al controllo del disponibile del salvadanaio.

La migrazione V2 aggiunge le tabelle di budget abituali, regole, modifiche per decorrenza e mensilità saltate.
I dati e le migrazioni precedenti non sono cancellati.


## Categorie modificabili

Il catalogo e personale per account. Ogni nuovo account parte con un solo esempio modificabile. Per creazione, modifica, eliminazione con trasferimento e migrazione V4 consulta [CATEGORIE.md](CATEGORIE.md). Negli esempi usa sempre gli ID restituiti da GET /api/categories; non esistono piu ID fissi come cibo e affitto.

## Spese condivise e nickname

Il profilo include nickname. Sono disponibili inviti da accettare, registri per coppia, quote personalizzabili e rimborsi parziali. Il budget personale segue i pagamenti effettivamente registrati; i rimborsi ricevuti aumentano il disponibile. GET /api/summary aggiunge sharedPaidCents e sharedReceivedCents. Consulta [SPESE_CONDIVISE.md](SPESE_CONDIVISE.md) per tutte le API e gli esempi di calcolo. La migrazione V5 conserva i dati esistenti.
