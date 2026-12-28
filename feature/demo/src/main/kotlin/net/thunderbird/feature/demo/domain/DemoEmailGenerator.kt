package net.thunderbird.feature.demo.domain

import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Generates random, well-designed demo emails so that a demo account always has
 * fresh content to show ("random demo emails can be added").
 */
class DemoEmailGenerator {

    suspend fun generate(count: Int, recipient: DemoPerson): List<DemoEmailPack> = withContext(Dispatchers.Default) {
        val senders = TEMPLATES.shuffled(Random(System.nanoTime()))
        (0 until count).map { i ->
            val template = senders[i % senders.size]
            val daysAgo = Random.nextInt(0, 20)
            val dateMs = System.currentTimeMillis() - daysAgo * DAY_MS - Random.nextInt(0, 20) * HOUR_MS
            DemoEmailPack(
                name = template.name + "-" + (i + 1),
                senderName = template.senderName,
                senderEmail = template.senderEmail,
                senderProfileImage = null,
                messages = listOf(
                    DemoEmailMessage(
                        subject = template.subjects.random(),
                        from = DemoPerson(template.senderEmail, template.senderName),
                        to = listOf(recipient),
                        sentDateMs = dateMs,
                        folder = if (Random.nextBoolean()) "Inbox" else template.folder,
                        unread = Random.nextBoolean(),
                        starred = Random.nextInt(6) == 0,
                        html = buildHtml(template),
                    ),
                ),
            )
        }
    }

    private fun buildHtml(template: Template): String {
        val greeting = GREETINGS.random()
        return """
            <div style="font-family:'Segoe UI',Roboto,Helvetica,Arial,sans-serif;max-width:600px;margin:0 auto;border:1px solid #e5e7eb;border-radius:12px;overflow:hidden;">
              <div style="background:${template.accent};padding:20px 24px;color:#ffffff;">
                <div style="font-size:20px;font-weight:700;">${template.senderName}</div>
              </div>
              <div style="padding:24px;font-size:15px;line-height:1.6;color:#374151;">
                <p>$greeting</p>
                <p>${template.bodies.random()}</p>
                <p>${template.bodies.random()}</p>
              </div>
              <div style="padding:14px 24px;background:#f9fafb;font-size:12px;color:#9ca3af;">
                This is a randomly generated demo email for the demo account.
              </div>
            </div>
        """.trimIndent()
    }

    data class Template(
        val name: String,
        val senderName: String,
        val senderEmail: String,
        val accent: String,
        val folder: String,
        val subjects: List<String>,
        val bodies: List<String>,
    )

    companion object {
        private const val DAY_MS = 24L * 60 * 60 * 1000
        private const val HOUR_MS = 60L * 60 * 1000

        private val GREETINGS = listOf(
            "Hi there,",
            "Hello!",
            "Dear customer, hello",
            "Good news!",
            "Hey, quick update:",
        )

        private val TEMPLATES = listOf(
            Template(
                name = "PayHere",
                senderName = "PayHere Bank",
                senderEmail = "no-reply@payhere.example",
                accent = "#1e40af",
                folder = "Inbox",
                subjects = listOf(
                    "Your monthly statement is ready",
                    "You received a payment of \$42.50",
                    "Security alert: new sign-in",
                ),
                bodies = listOf(
                    "Your account balance changed since our last update. Please review the details in your dashboard.",
                    "A new transaction was authorized on your card ending in 4821. If this wasn't you, contact support.",
                ),
            ),
            Template(
                name = "CloudNet",
                senderName = "CloudNet",
                senderEmail = "hello@cloudnet.example",
                accent = "#0891b2",
                folder = "Inbox",
                subjects = listOf(
                    "Your build finished successfully",
                    "Downtime scheduled this weekend",
                    "New regions available",
                ),
                bodies = listOf(
                    "All systems are operational. Deployment #8842 completed in 42 seconds.",
                    "We are adding two new regions next month, at no extra cost for your plan.",
                ),
            ),
            Template(
                name = "TravelGo",
                senderName = "TravelGo",
                senderEmail = "deals@travelgo.example",
                accent = "#ea580c",
                folder = "Promotions",
                subjects = listOf(
                    "Flights to Lisbon from \$89",
                    "Your dream trip is 30% off",
                    "Weekend getaway ideas",
                ),
                bodies = listOf(
                    "Escape the routine: hand-picked destinations with prices you won't believe.",
                    "Autumn is the perfect time to explore. Here are this week's trending cities.",
                ),
            ),
            Template(
                name = "Foodly",
                senderName = "Foodly",
                senderEmail = "orders@foodly.example",
                accent = "#16a34a",
                folder = "Promotions",
                subjects = listOf(
                    "Your order is on its way!",
                    "20% off your next order",
                    "New restaurants near you",
                ),
                bodies = listOf(
                    "Your order has been picked up and will arrive in about 25 minutes.",
                    "Three new restaurants just joined Foodly in your area. Craving sushi tonight?",
                ),
            ),
            Template(
                name = "SecureLock",
                senderName = "SecureLock",
                senderEmail = "alerts@securelock.example",
                accent = "#7c2d12",
                folder = "Inbox",
                subjects = listOf(
                    "Two-factor authentication enabled",
                    "Password changed successfully",
                    "Recovery codes updated",
                ),
                bodies = listOf(
                    "A security setting on your account was updated. If this was you, no action is needed.",
                    "Keep your recovery codes safe - they are the only way back in if you lose your device.",
                ),
            ),
        )
    }
}
