package io.github.hiveko.presentationtweaks;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.times;

import org.mockito.InOrder;
import org.mockito.MockedStatic;
import org.mockito.verification.VerificationMode;

/** Give static call failures a common JUnit diagnostic including the mocked owner and expected count or order. */
public final class StaticCalls {
    private StaticCalls() {}

    public static void assertInOrder(InOrder order, MockedStatic<?> owner, MockedStatic.Verification call) {
        assertDoesNotThrow(() -> order.verify(owner, call), () -> "Expected call in sequence on " + owner);
    }

    public static void assertCalls(MockedStatic<?> owner, MockedStatic.Verification call) {
        assertCalls(owner, call, times(1));
    }

    public static void assertCalls(MockedStatic<?> owner, MockedStatic.Verification call, VerificationMode mode) {
        assertDoesNotThrow(() -> owner.verify(call, mode), () -> "Expected " + mode + " on " + owner);
    }
}
