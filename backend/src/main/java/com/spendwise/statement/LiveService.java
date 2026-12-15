package com.spendwise.statement;

import com.spendwise.common.ApiException;
import com.spendwise.common.AppTime;
import com.spendwise.common.Money;
import com.spendwise.notification.AlertService;
import com.spendwise.report.UpcomingService;
import com.spendwise.transaction.Transaction;
import com.spendwise.transaction.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/** Saves a payment the moment the user's phone passes on the bank's SMS. The link can only add payments: it can't read anything. */
@Service
@RequiredArgsConstructor
class LiveService {
    private static final int MAX_LENGTH = 2000;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final BankLinkRepository links;
    private final BankMessageRepository messages;
    private final TransactionRepository transactions;
    private final StatementService statements;
    private final UpcomingService upcoming;
    private final AlertService alerts;
    private final AppTime time;
    private final JsonMapper mapper;

    record Status(boolean connected, Instant createdAt, Instant lastReceivedAt, String lastResult, String lastTransactionId, String lastPayment) {
        static final Status OFF = new Status(false, null, null, null, null, null);
    }

    record Received(String result, String message) {
    }

    private static String hash(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Transactional(readOnly = true)
    public Status status(Long userId) {
        return links.findById(userId).map(l -> new Status(true, l.getCreatedAt(), l.getLastReceivedAt(), l.getLastResult(),
                l.getLastTransactionId() == null ? null : String.valueOf(l.getLastTransactionId()),
                l.getLastTransactionId() == null ? null : transactions.findByIdAndUserId(l.getLastTransactionId(), userId).map(LiveService::describe).orElse(null))).orElse(Status.OFF);
    }

    /** Returns the secret once. A new link replaces the old one, which stops working. */
    @Transactional
    public String connect(Long userId) {
        byte[] secret = new byte[32];
        RANDOM.nextBytes(secret);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
        BankLink l = links.findById(userId).orElseGet(BankLink::new);
        l.setUserId(userId);
        l.setTokenHash(hash(token));
        l.setCreatedAt(time.now());
        l.setLastReceivedAt(null);
        l.setLastResult(null);
        links.save(l);
        return token;
    }

    @Transactional
    public void disconnect(Long userId) {
        links.findById(userId).ifPresent(links::delete);
    }

    @Transactional
    public Received receive(String token, String body) {
        BankLink link = links.lockByHash(hash(token)).orElseThrow(() -> new ApiException(404, "LINK_NOT_FOUND", "This link is not active. Make a new one in SpendWise.", null));
        Received r = handle(link, text(body));
        link.setLastReceivedAt(time.now());
        if (!r.result().equals("duplicate")) link.setLastResult(r.message().length() <= 200 ? r.message() : r.message().substring(0, 200));
        return r;
    }

    /** Shortcuts can send JSON or plain text. With JSON, any field name works. */
    private String text(String body) {
        String s = body.trim();
        if (!s.startsWith("{")) return s;
        try {
            StringBuilder all = new StringBuilder();
            for (Map.Entry<String, JsonNode> e : mapper.readTree(s).properties()) {
                if (e.getValue().isString()) all.append(e.getValue().stringValue()).append('\n');
            }
            return all.toString().trim();
        } catch (JacksonException e) {
            return s;
        }
    }

    private Received handle(BankLink link, String text) {
        Long userId = link.getUserId();
        if (text.isEmpty() || text.equalsIgnoreCase("test")) return new Received("connected", "Your iPhone is connected");
        BankAlert a = text.length() > MAX_LENGTH ? null : BankAlert.read(text);
        if (a == null) return new Received("ignored", "Received a message that isn't a completed payment, or that SpendWise couldn't read. Nothing was saved");

        Instant now = time.now();
        String fingerprint = hash(time.today() + "|" + text.replaceAll("\\s+", " "));
        if (messages.existsByUserIdAndFingerprint(userId, fingerprint) || alreadySaved(userId, a, now)) {
            return new Received("duplicate", Money.format(a.amount()) + " · " + a.title() + " was already saved");
        }

        Transaction t = new Transaction();
        t.setUserId(userId);
        t.setTitle(a.title());
        t.setAmount(Money.scale(a.amount()));
        t.setType(a.type());
        t.setCategory(statements.suggest(userId, a.type(), a.title(), a.title()));
        t.setOccurredAt(when(a.date(), now));
        t.setPaymentMethod(a.paymentMethod());
        t.setDescription("Added live from a bank SMS");
        t.setBankRef(a.reference());
        transactions.saveAndFlush(t);
        BankMessage m = new BankMessage();
        m.setUserId(userId);
        m.setFingerprint(fingerprint);
        m.setTransactionId(t.getId());
        m.setCreatedAt(now);
        messages.save(m);
        messages.forget(userId, now.minus(Duration.ofDays(7)));

        link.setLastTransactionId(t.getId());
        upcoming.settle(userId, t);
        if ("expense".equals(t.getType())) alerts.checkBudget(userId, t.getCategory(), t.getOccurredAt());
        return new Received("saved", describe(t));
    }

    private static String describe(Transaction t) {
        return Money.format(t.getAmount()) + ("income".equals(t.getType()) ? " received · " : " paid · ") + t.getTitle();
    }

    /** The same bank reference, or a second SMS about the same payment within three minutes. */
    private boolean alreadySaved(Long userId, BankAlert a, Instant now) {
        if (a.reference() != null && same(a, transactions.between(userId, now.minus(Duration.ofDays(10)), now.plus(Duration.ofDays(1))), true)) return true;
        return same(a, messages.savedSince(userId, now.minus(Duration.ofMinutes(3))), false);
    }

    private static boolean same(BankAlert a, List<Transaction> saved, boolean byReference) {
        return saved.stream().anyMatch(t -> t.getType().equals(a.type()) && t.getAmount().compareTo(Money.scale(a.amount())) == 0
                && (byReference ? a.reference().equalsIgnoreCase(t.getBankRef()) : a.reference() == null || t.getBankRef() == null));
    }

    /** Messages can arrive late, so a recent date in the text wins over "now". */
    private Instant when(LocalDate date, Instant now) {
        LocalDate today = time.today();
        return date != null && date.isBefore(today) && !date.isBefore(today.minusDays(10)) ? time.noon(date) : now;
    }
}
