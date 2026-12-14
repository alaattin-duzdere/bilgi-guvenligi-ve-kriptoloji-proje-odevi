package securechat.crypto.kex;

import org.junit.jupiter.api.Test;
import securechat.crypto.KeyExchange;
import securechat.crypto.KeyExchangeMethod;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class KeyExchangeFactoryTest {

    @Test
    void createsDistinctInstancesForEachSupportedMethod() {
        for (KeyExchangeMethod method : KeyExchangeMethod.values()) {
            KeyExchange first = KeyExchangeFactory.create(method);
            KeyExchange second = KeyExchangeFactory.create(method);

            assertNotNull(first);
            assertEquals(method, first.getMethod());
            assertNotSame(first, second);
        }
    }

    @Test
    void rejectsNullMethod() {
        assertThrows(NullPointerException.class, () -> KeyExchangeFactory.create(null));
    }
}
