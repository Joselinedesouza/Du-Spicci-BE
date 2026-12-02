# Spese condivise

La sezione **Spese condivise** permette di collegare altri utenti tramite nickname e tenere un registro separato per ciascuna coppia. Il registro influisce sul budget personale quando vengono registrati pagamenti o rimborsi.

## Come iniziare

1. Scegli e salva il tuo nickname nella sezione Spese condivise. Gli account esistenti ricevono un nickname iniziale automatico modificabile. In registrazione è possibile sceglierlo subito.
2. Chiedi il nickname all'altra persona, inseriscilo senza `@` e invia l'invito.
3. La persona trova l'invito nella propria sezione e sceglie **Accetta invito**. Fino all'accettazione il registro non è accessibile. Gli inviti possono essere rifiutati o annullati da chi li ha inviati.
4. Seleziona il contatto e aggiungi la prima spesa indicando totale, chi ha pagato, data e descrizione. Le quote partono a metà; puoi personalizzare la tua quota, mentre l'altra è la differenza rispetto al totale. Per un centesimo dispari la divisione automatica assegna il centesimo in più all'altra quota; il riepilogo mostra entrambe.

I nickname non distinguono maiuscole e minuscole. Devono contenere tra 3 e 40 caratteri, iniziare con una lettera e usare solo lettere ASCII, numeri e `_`. Devono essere univoci. Cambiare nickname non cancella collegamenti o movimenti.

## Budget e saldo

Il saldo del registro misura il credito o debito tra le due persone, su tutti i mesi. Il budget personale segue invece i pagamenti nella data registrata.

Esempio con budget iniziale di 1.000 € ciascuno:

| Operazione | Disponibile di Anna | Disponibile di Luca | Saldo tra voi |
| --- | --- | --- | --- |
| Anna paga una spesa di 100 €, metà ciascuno | 900 € | 1.000 € | Luca deve 50 € ad Anna |
| Luca registra un rimborso di 20 € | 920 € | 980 € | Luca deve ancora 30 € |
| Luca registra il saldo di 30 € | 950 € | 950 € | Siete in pari |

La data del rimborso determina il mese dei due effetti: uscita per chi rimborsa, entrata per chi riceve. Un rimborso a dicembre non modifica il budget di novembre. L'importo rimborsato non può superare il debito attuale; sono ammessi rimborsi parziali. Solo la persona in debito può registrare il proprio rimborso. L'app non trasferisce denaro: bisogna registrare un pagamento già effettuato.

Le spese del mese nel riepilogo personale comprendono le spese personali, i totali condivisi pagati e i rimborsi inviati. I rimborsi ricevuti aumentano il disponibile e sono indicati separatamente. Il grafico rappresenta le uscite; le categorie e la lista delle spese personali continuano a contenere soltanto le spese personali. Il registro condiviso mostra i relativi movimenti, quindi non bisogna reinserirli nell'elenco personale.

`Disponibile = budget - spese personali - pagamenti condivisi - rimborsi inviati - netto salvadanaio + rimborsi ricevuti`.

Il limite per versare nel salvadanaio tiene conto anche di questi movimenti. Come per le spese personali, è possibile registrare uscite superiori al budget: il disponibile diventa negativo.

## Correzioni e riservatezza

Entrambi gli utenti possono vedere il registro e inserire spese. Solo chi ha inserito un movimento può modificarlo o eliminarlo. Per correggere un rimborso occorre eliminarlo e registrarlo nuovamente. Le correzioni ricalcolano saldo e budget; i rimborsi già registrati restano nello storico anche quando una correzione cambia chi risulta in debito.

Il collegamento condivide soltanto questo registro e il nickname/nome dell'altro utente. Non dà accesso a email, categorie, spese personali, budget o salvadanaio del contatto. Un terzo utente non può leggere o modificare il registro. Per vedere gli inviti e gli aggiornamenti dell'altro utente usa **Aggiorna inviti**, **Aggiorna registro** o il pulsante generale di aggiornamento. Notifiche, collegamenti, registro e riepilogo personale si aggiornano automaticamente ogni 5 secondi quando l'app e aperta.

## API

Tutti gli endpoint richiedono sessione autenticata; POST, PUT e DELETE richiedono CSRF. Non inviare mai il proprio `userId`: è ricavato dalla sessione.

| Metodo | Percorso | Comportamento |
| --- | --- | --- |
| PUT | `/api/auth/nickname` | Corpo `{ "nickname": "anna_99" }`, restituisce il profilo aggiornato |
| GET | `/api/shared/connections` | Collegamenti accettati e inviti in attesa dell'utente |
| POST | `/api/shared/connections` | Corpo `{ "nickname": "luca_99" }`, crea invito, `201` |
| POST | `/api/shared/connections/{id}/respond` | Corpo `{ "accept": true, "version": 0 }`, solo destinatario |
| DELETE | `/api/shared/connections/{id}?version=0` | Annulla il proprio invito ancora in attesa |
| GET | `/api/shared/connections/{id}/entries?page=0&size=20` | Registro paginato su tutti i mesi, data decrescente |
| GET | `/api/shared/connections/{id}/balance?month=2026-11` | Saldo complessivo e totali del mese selezionato |
| POST | `/api/shared/connections/{id}/expenses` | Crea una spesa condivisa, `201` |
| PUT | `/api/shared/connections/{id}/expenses/{entryId}` | Modifica una propria spesa con `version` |
| POST | `/api/shared/connections/{id}/settlements` | Registra il proprio rimborso, `201` |
| DELETE | `/api/shared/connections/{id}/entries/{entryId}?version=0` | Elimina un proprio movimento e ricalcola saldo/budget |

Spesa condivisa (le quote sono relative all'utente che sta effettuando la richiesta):

```json
{
  "payerId": "UUID_DI_UNO_DEI_DUE_UTENTI",
  "amountCents": 10000,
  "myShareCents": 5000,
  "date": "2026-11-20",
  "note": "Spesa comune"
}
```

Rimborso:

```json
{
  "amountCents": 2000,
  "date": "2026-11-20",
  "note": "Rimborso parziale"
}
```

Gli importi sono interi in centesimi, massimi 100000000000; totale e rimborso devono essere positivi, la quota può andare da zero al totale. Date ammesse dal 1900 al 9999. Descrizione obbligatoria, massimo 100 caratteri. Il saldo positivo indica un credito verso l'altra persona, quello negativo un debito.

`GET /api/summary` aggiunge `sharedPaidCents` (pagamenti di spese condivise e rimborsi inviati) e `sharedReceivedCents` (rimborsi ricevuti). Non vengono create copie nella tabella delle spese personali.

Le scritture bloccano gli utenti coinvolti in ordine stabile, così due rimborsi simultanei non possono superare lo stesso debito e i conteggi restano coerenti con il salvadanaio. Versioni superate e inviti doppi restituiscono `409`. Sono ammessi al massimo 20 inviti inviati in attesa; reinvitare dopo un rifiuto richiede almeno un minuto dall'invio precedente. La migrazione V5 aggiunge nickname, collegamenti e registro senza cancellare dati esistenti.

Riavvia il backend dopo l'aggiornamento e ricarica il frontend. Le categorie personali e le precedenti funzionalità restano disponibili.

## Notifiche e badge

Il badge rosso su Spese condivise conta gli aggiornamenti non letti ricevuti dagli altri utenti: inviti, risposte, annullamenti, spese, modifiche, eliminazioni e rimborsi. Le notifiche restano nel database e compaiono anche al successivo accesso. Aprire la sezione segna come lette le notifiche caricate, preservando quelle arrivate nel frattempo. La migrazione V6 notifica anche gli inviti precedenti ancora in attesa.

GET /api/shared/notifications restituisce unreadCount, latestId e gli ultimi 30 eventi personali. PUT /api/shared/notifications/read richiede CSRF e throughId nel JSON: vengono lette solo le proprie notifiche fino a quel numero. La notifica viene salvata nella stessa transazione del movimento; le azioni fallite non generano aggiornamenti.
