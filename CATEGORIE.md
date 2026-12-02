## Categorie personali

Ogni account nuovo parte con una sola categoria, **Spesa di esempio**, modificabile ed eliminabile. Non vengono aggiunte automaticamente altre categorie. Nella sezione **Categorie** puoi creare le tue, scegliere nome, colore e limite abituale mensile, oppure modificare ed eliminare quelle esistenti.

Il limite abituale è il valore usato nei mesi che non hanno un limite personalizzato per quella categoria. Modificarlo non sovrascrive i limiti salvati nel budget mensile o nel budget abituale.

Per eliminare una categoria già collegata a spese o ricorrenze devi scegliere una categoria di destinazione. Il trasferimento conserva importi, date, storico e regole ricorrenti; i limiti espliciti dei budget vengono sommati nella destinazione. Se non ci sono spese o ricorrenze, puoi eliminarla senza trasferimento: vengono rimossi i suoi limiti dai budget. L'ultima categoria può essere eliminata se non usata e non viene ricreata automaticamente. Per aggiungere nuove spese dovrai prima creare una categoria.

La migrazione **V4__personal_categories** conserva le categorie già usate da ciascun account, trasferendo tutti i riferimenti in copie personali. Elimina dal catalogo condiviso le categorie predefinite non utilizzate. Un account esistente senza riferimenti riceve una sola categoria di esempio. Nessun movimento viene cancellato.

Riavvia il backend per applicare la migrazione, quindi aggiorna il frontend. Nome e colore della categoria sono condivisi tra tutti i mesi del tuo account.

### API categorie

Login e CSRF sono richiesti per le scritture. L'utente viene ricavato dalla sessione.

| Metodo | Percorso | Risultato |
| --- | --- | --- |
| GET | `/api/categories` | Soltanto le proprie categorie, con `id`, `name`, `defaultLimitCents`, `color`, `version` |
| POST | `/api/categories` | Crea una categoria e restituisce `201` |
| PUT | `/api/categories/{id}` | Aggiorna nome, colore e limite, controllando `version` |
| DELETE | `/api/categories/{id}?version=0` | Elimina una categoria non usata in spese o ricorrenze, risposta `204` |
| DELETE | `/api/categories/{id}?version=0&replacementId=ID_DESTINAZIONE` | Trasferisce i riferimenti a una propria categoria ed elimina quella di origine |

Corpo di creazione:

```json
{
  "name": "Casa",
  "defaultLimitCents": 70000,
  "color": "#759186"
}
```

Per la modifica aggiungi `version`, copiandola dall'ultima risposta. Il nome deve contenere da 1 a 80 caratteri e non deve duplicare un'altra propria categoria, ignorando maiuscole e spazi ai bordi. Il limite deve essere un intero tra 0 e 100000000000 centesimi; il colore deve avere formato `#RRGGBB`.

Gli ID sono generati dal backend: usa quelli restituiti da GET/POST. Le vecchie stringhe fisse come `cibo` e `affitto` non sono più valide. Anche spese, filtri, budget e ricorrenze accettano solo ID delle proprie categorie.

Una categoria altrui restituisce `404` in modifica/eliminazione; usare un ID altrui in una spesa, ricorrenza o limite restituisce `400`. Versioni superate, nomi duplicati ed eliminazioni senza la destinazione necessaria restituiscono `409`. Il trasferimento è atomico: se la somma dei limiti supera il massimo, l'intera operazione viene annullata con `400`.
