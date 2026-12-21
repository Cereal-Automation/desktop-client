package com.cereal.client.infrastructure.data.notification

import com.cereal.client.domain.model.exception.NotificationDeliveryException
import com.cereal.client.domain.model.notification.EmailNotificationData
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import java.net.ServerSocket
import kotlin.test.assertFailsWith

class EmailNotificationStrategyTest {
    @Test
    fun `a refused SMTP connection is reported as unreachable`() =
        runTest {
            // A port that was just free: nothing listens there, so the connection is refused.
            val closedPort = ServerSocket(0).use { it.localPort }

            assertFailsWith<NotificationDeliveryException.Unreachable> {
                EmailNotificationStrategy().send(
                    EmailNotificationData(
                        to = "you@example.com",
                        from = "me@example.com",
                        subject = "Test",
                        body = "Hi",
                        smtpHost = "127.0.0.1",
                        smtpPort = closedPort,
                        username = "user",
                        password = "pass",
                        useTls = false,
                    ),
                )
            }
        }
}
