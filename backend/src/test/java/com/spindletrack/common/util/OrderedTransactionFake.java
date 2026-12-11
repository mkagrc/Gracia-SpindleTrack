package com.spindletrack.common.util;

import static org.mockito.Mockito.mock;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.api.core.ApiFutures;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Transaction;
import org.mockito.invocation.InvocationOnMock;

/**
 * Transaction mock that enforces Firestore's rule: every read must happen
 * before the first write. Tests register read results with {@link #read}.
 */
public final class OrderedTransactionFake {
    public record Write(String operation, DocumentReference reference, Map<String, Object> data) {}

    private final Map<DocumentReference, DocumentSnapshot> reads = new LinkedHashMap<>();
    private final List<Write> writes = new ArrayList<>();
    private final Transaction transaction;
    private boolean wrote;
    private DocumentSnapshot missing;

    public OrderedTransactionFake() {
        this.transaction = mock(Transaction.class, this::answer);
    }

    public OrderedTransactionFake read(DocumentReference reference, DocumentSnapshot snapshot) {
        reads.put(reference, snapshot);
        return this;
    }

    public Transaction transaction() {
        return transaction;
    }

    public List<Write> writes() {
        return List.copyOf(writes);
    }

    private Object answer(InvocationOnMock invocation) {
        String method = invocation.getMethod().getName();
        if ("toString".equals(method)) return "OrderedTransactionFake";
        if ("hashCode".equals(method)) return System.identityHashCode(transaction);
        if ("equals".equals(method)) return transaction == invocation.getArgument(0);
        if ("get".equals(method)) {
            if (wrote) {
                throw new IllegalStateException("Firestore transactions require all reads to be executed before all writes");
            }
            Object target = invocation.getArgument(0);
            if (!(target instanceof DocumentReference reference)) {
                throw new UnsupportedOperationException("Only document reads are faked.");
            }
            return ApiFutures.immediateFuture(reads.getOrDefault(reference, missingSnapshot()));
        }
        if (List.of("set", "update", "create", "delete").contains(method)) {
            wrote = true;
            @SuppressWarnings("unchecked")
            Map<String, Object> data = invocation.getArguments().length > 1
                    && invocation.getArgument(1) instanceof Map<?, ?> values ? (Map<String, Object>) values : Map.of();
            writes.add(new Write(method, invocation.getArgument(0), data));
            return null;
        }
        throw new UnsupportedOperationException("Transaction method is not faked: " + method);
    }

    private DocumentSnapshot missingSnapshot() {
        if (missing == null) {
            missing = mock(DocumentSnapshot.class);
            org.mockito.Mockito.when(missing.exists()).thenReturn(false);
        }
        return missing;
    }
}
