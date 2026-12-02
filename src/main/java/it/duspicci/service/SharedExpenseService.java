package it.duspicci.service;

import it.duspicci.dto.BudgetDtos.PageResponse;
import it.duspicci.dto.SharedDtos.*;
import it.duspicci.entity.*;
import it.duspicci.exception.ApiException;
import it.duspicci.repository.*;

import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class SharedExpenseService {
    private final UserRepository users;
    private final ConnectionRepository connections;
    private final SharedEntryRepository entries;
    private final SharedNotificationService notifications;

    public SharedExpenseService(
            UserRepository users,
            ConnectionRepository connections,
            SharedEntryRepository entries,
            SharedNotificationService notifications) {
        this.users = users;
        this.connections = connections;
        this.entries = entries;
        this.notifications = notifications;
    }

    public List<ConnectionResponse> connections(UUID userId) {
        return connections
                .findByFirstUserIdOrSecondUserIdOrderByCreatedAtDesc(userId, userId)
                .stream()
                .filter(c -> c.getStatus() != UserConnection.Status.DECLINED)
                .map(c -> response(userId, c))
                .toList();
    }

    @Transactional
    public ConnectionResponse invite(UUID userId, InviteRequest request) {
        var other =
                users.findByNickname(request.nickname().toLowerCase(Locale.ROOT))
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                HttpStatus.NOT_FOUND,
                                                "Nickname non trovato. Controllalo con la persona"
                                                        + " che vuoi invitare."));
        if (other.getId().equals(userId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Non puoi invitare te stesso.");
        }
        lockPair(userId, other.getId());
        UUID first = firstId(userId, other.getId());
        UUID second = first.equals(userId) ? other.getId() : userId;
        var connection = connections.findByFirstUserIdAndSecondUserId(first, second).orElse(null);
        if (connection != null && connection.getStatus() != UserConnection.Status.DECLINED) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Hai già un collegamento o un invito in attesa con questo utente.");
        }
        if (connection != null
                && connection.getCreatedAt().plusSeconds(60).isAfter(Instant.now())) {
            throw new ApiException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Aspetta un minuto prima di inviare nuovamente questo invito.");
        }
        if (connections.countByInvitedByAndStatus(userId, UserConnection.Status.PENDING) >= 20) {
            throw new ApiException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Hai già 20 inviti in attesa. Annullane uno prima di continuare.");
        }
        if (connection == null) {
            connection = new UserConnection();
            connection.setFirstUserId(first);
            connection.setSecondUserId(second);
        }
        connection.setInvitedBy(userId);
        connection.setStatus(UserConnection.Status.PENDING);
        connection.setCreatedAt(Instant.now());
        connections.saveAndFlush(connection);
        notifyOther(userId, connection, "ti ha invitato a condividere le spese.");
        return response(userId, connection);
    }

    @Transactional
    public ConnectionResponse respond(UUID userId, UUID id, RespondRequest request) {
        var connection = owned(userId, id, false);
        lockPair(connection.getFirstUserId(), connection.getSecondUserId());
        checkVersion(connection.getVersion(), request.version());
        if (connection.getStatus() != UserConnection.Status.PENDING
                || connection.getInvitedBy().equals(userId)) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Puoi rispondere soltanto a un invito ricevuto ancora in attesa.");
        }
        connection.setStatus(
                request.accept() ? UserConnection.Status.ACCEPTED : UserConnection.Status.DECLINED);
        connections.saveAndFlush(connection);
        notifyOther(
                userId,
                connection,
                request.accept() ? "ha accettato il tuo invito." : "ha rifiutato il tuo invito.");
        return response(userId, connection);
    }

    @Transactional
    public void cancel(UUID userId, UUID id, Long version) {
        var connection = owned(userId, id, false);
        lockPair(connection.getFirstUserId(), connection.getSecondUserId());
        checkVersion(connection.getVersion(), version);
        if (connection.getStatus() != UserConnection.Status.PENDING
                || !connection.getInvitedBy().equals(userId)) {
            throw new ApiException(
                    HttpStatus.CONFLICT, "Puoi annullare soltanto un tuo invito ancora in attesa.");
        }
        connection.setStatus(UserConnection.Status.DECLINED);
        connections.saveAndFlush(connection);
        notifyOther(userId, connection, "ha annullato l'invito.");
    }

    public PageResponse<EntryResponse> ledger(UUID userId, UUID id, int page, int size) {
        var connection = owned(userId, id, true);
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Usa page >= 0 e size tra 1 e 100.");
        }
        var result =
                entries.findByConnectionId(
                        id,
                        PageRequest.of(
                                page,
                                size,
                                Sort.by(
                                        Sort.Order.desc("date"),
                                        Sort.Order.desc("createdAt"),
                                        Sort.Order.asc("id"))));
        return new PageResponse<>(
                result.getContent().stream()
                        .map(e -> entryResponse(userId, connection, e))
                        .toList(),
                page,
                size,
                result.getTotalElements(),
                result.getTotalPages());
    }

    public BalanceResponse balance(UUID userId, UUID id, String month) {
        var connection = owned(userId, id, true);
        YearMonth selected = parseMonth(month);
        long paid = 0;
        long received = 0;
        long total = 0;
        long share = 0;
        for (var entry : entries.findByConnectionIdOrderByDateAscCreatedAtAsc(id)) {
            if (!YearMonth.from(entry.getDate()).equals(selected)) continue;
            if (entry.getPayerId().equals(userId)) paid += entry.getAmountCents();
            else if (entry.getKind() == SharedEntry.Kind.SETTLEMENT)
                received += entry.getAmountCents();
            if (entry.getKind() == SharedEntry.Kind.EXPENSE) {
                total += entry.getAmountCents();
                share += myShare(userId, connection, entry);
            }
        }
        return new BalanceResponse(
                currentBalance(userId, connection), paid, received, total, share);
    }

    @Transactional
    public EntryResponse createExpense(UUID userId, UUID id, ExpenseRequest request) {
        var connection = lockedConnection(userId, id);
        if (request.version() != null)
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "Non inviare version per una nuova spesa condivisa.");
        var entry = new SharedEntry();
        entry.setConnectionId(id);
        entry.setCreatedBy(userId);
        entry.setKind(SharedEntry.Kind.EXPENSE);
        apply(userId, connection, entry, request);
        entries.saveAndFlush(entry);
        notifyOther(userId, connection, "ha aggiunto una spesa condivisa: " + entry.getNote());
        return entryResponse(userId, connection, entry);
    }

    @Transactional
    public EntryResponse updateExpense(
            UUID userId, UUID connectionId, UUID id, ExpenseRequest request) {
        var connection = lockedConnection(userId, connectionId);
        var entry = ownEntry(userId, connectionId, id);
        checkVersion(entry.getVersion(), request.version());
        if (entry.getKind() != SharedEntry.Kind.EXPENSE) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Per correggere un rimborso, eliminalo e registralo di nuovo.");
        }
        apply(userId, connection, entry, request);
        entries.saveAndFlush(entry);
        notifyOther(userId, connection, "ha modificato una spesa condivisa: " + entry.getNote());
        return entryResponse(userId, connection, entry);
    }

    @Transactional
    public EntryResponse settle(UUID userId, UUID id, SettlementRequest request) {
        var connection = lockedConnection(userId, id);
        validDate(request.date());
        long balance = currentBalance(userId, connection);
        if (balance >= 0 || request.amountCents() > -balance) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Il rimborso supera il tuo debito attuale. Aggiorna il saldo e riprova.");
        }
        var entry = new SharedEntry();
        entry.setConnectionId(id);
        entry.setCreatedBy(userId);
        entry.setPayerId(userId);
        entry.setKind(SharedEntry.Kind.SETTLEMENT);
        entry.setAmountCents(request.amountCents());
        entry.setFirstShareCents(0);
        entry.setDate(request.date());
        entry.setNote(request.note().trim());
        entries.saveAndFlush(entry);
        notifyOther(userId, connection, "ha registrato un rimborso: " + entry.getNote());
        return entryResponse(userId, connection, entry);
    }

    @Transactional
    public void delete(UUID userId, UUID connectionId, UUID id, Long version) {
        var connection = lockedConnection(userId, connectionId);
        var entry = ownEntry(userId, connectionId, id);
        checkVersion(entry.getVersion(), version);
        entries.delete(entry);
        entries.flush();
        notifyOther(userId, connection, "ha eliminato un movimento condiviso: " + entry.getNote());
    }

    private void notifyOther(UUID actor, UserConnection connection, String message) {
        UUID recipient =
                connection.getFirstUserId().equals(actor)
                        ? connection.getSecondUserId()
                        : connection.getFirstUserId();
        String nickname = users.findById(actor).orElseThrow().getNickname();
        notifications.send(recipient, connection.getId(), "@" + nickname + " " + message);
    }

    private void apply(
            UUID userId, UserConnection connection, SharedEntry entry, ExpenseRequest request) {
        validDate(request.date());
        if (!isMember(connection, request.payerId())
                || request.myShareCents() > request.amountCents()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Controlla chi ha pagato e le quote: la somma deve corrispondere al totale.");
        }
        entry.setPayerId(request.payerId());
        entry.setAmountCents(request.amountCents());
        entry.setFirstShareCents(
                connection.getFirstUserId().equals(userId)
                        ? request.myShareCents()
                        : request.amountCents() - request.myShareCents());
        entry.setDate(request.date());
        entry.setNote(request.note().trim());
    }

    private long currentBalance(UUID userId, UserConnection connection) {
        long result = 0;
        for (var entry : entries.findByConnectionIdOrderByDateAscCreatedAtAsc(connection.getId())) {
            if (entry.getKind() == SharedEntry.Kind.SETTLEMENT) {
                result +=
                        entry.getPayerId().equals(userId)
                                ? entry.getAmountCents()
                                : -entry.getAmountCents();
            } else {
                result +=
                        (entry.getPayerId().equals(userId) ? entry.getAmountCents() : 0)
                                - myShare(userId, connection, entry);
            }
        }
        return result;
    }

    private long myShare(UUID userId, UserConnection connection, SharedEntry entry) {
        return connection.getFirstUserId().equals(userId)
                ? entry.getFirstShareCents()
                : entry.getAmountCents() - entry.getFirstShareCents();
    }

    private EntryResponse entryResponse(UUID userId, UserConnection connection, SharedEntry entry) {
        long share =
                entry.getKind() == SharedEntry.Kind.EXPENSE
                        ? myShare(userId, connection, entry)
                        : 0;
        return new EntryResponse(
                entry.getId(),
                entry.getKind().name(),
                entry.getPayerId(),
                entry.getCreatedBy(),
                entry.getAmountCents(),
                share,
                entry.getKind() == SharedEntry.Kind.EXPENSE ? entry.getAmountCents() - share : 0,
                entry.getDate(),
                entry.getNote(),
                entry.getVersion(),
                entry.getCreatedBy().equals(userId));
    }

    private ConnectionResponse response(UUID userId, UserConnection connection) {
        var otherId =
                connection.getFirstUserId().equals(userId)
                        ? connection.getSecondUserId()
                        : connection.getFirstUserId();
        var other = users.findById(otherId).orElseThrow();
        return new ConnectionResponse(
                connection.getId(),
                otherId,
                other.getNickname(),
                other.getDisplayName(),
                connection.getStatus().name(),
                !connection.getInvitedBy().equals(userId),
                connection.getVersion());
    }

    private UserConnection owned(UUID userId, UUID id, boolean accepted) {
        var connection =
                connections
                        .findById(id)
                        .filter(c -> isMember(c, userId))
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                HttpStatus.NOT_FOUND, "Collegamento non trovato."));
        if (accepted && connection.getStatus() != UserConnection.Status.ACCEPTED) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Il registro si apre solo dopo l'accettazione dell'invito.");
        }
        return connection;
    }

    private UserConnection lockedConnection(UUID userId, UUID id) {
        var connection = owned(userId, id, true);
        lockPair(connection.getFirstUserId(), connection.getSecondUserId());
        return connection;
    }

    private SharedEntry ownEntry(UUID userId, UUID connectionId, UUID id) {
        var entry =
                entries.findByIdAndConnectionId(id, connectionId)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                HttpStatus.NOT_FOUND,
                                                "Movimento condiviso non trovato."));
        if (!entry.getCreatedBy().equals(userId)) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "Può correggere o eliminare il movimento soltanto chi lo ha inserito.");
        }
        return entry;
    }

    private boolean isMember(UserConnection connection, UUID id) {
        return connection.getFirstUserId().equals(id) || connection.getSecondUserId().equals(id);
    }

    private UUID firstId(UUID left, UUID right) {
        return left.toString().compareTo(right.toString()) < 0 ? left : right;
    }

    private void lockPair(UUID left, UUID right) {
        UUID first = firstId(left, right);
        UUID second = first.equals(left) ? right : left;
        users.findForUpdate(first).orElseThrow();
        users.findForUpdate(second).orElseThrow();
    }

    private void checkVersion(Long actual, Long supplied) {
        if (supplied == null || !supplied.equals(actual)) {
            throw new ApiException(
                    HttpStatus.CONFLICT, "I dati sono cambiati. Aggiorna il registro e riprova.");
        }
    }

    private YearMonth parseMonth(String value) {
        try {
            if (!value.matches("\\d{4}-(0[1-9]|1[0-2])")) throw new IllegalArgumentException();
            var month = YearMonth.parse(value);
            if (month.getYear() < 1900 || month.getYear() > 9999)
                throw new IllegalArgumentException();
            return month;
        } catch (RuntimeException exception) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Usa il mese nel formato YYYY-MM, con anno tra 1900 e 9999.");
        }
    }

    private void validDate(LocalDate date) {
        if (date.getYear() < 1900 || date.getYear() > 9999) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Data non valida.");
        }
    }
}
