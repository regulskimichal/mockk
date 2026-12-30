package io.mockk.fullvalue

import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import java.time.LocalDate
import java.util.Optional
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Value-based classes of the JDK, such as [LocalDate], [Optional] and the primitive wrappers.
 *
 * Before JDK 28 they are regular classes, and these tests pass. The assertions are also what is expected
 * on newer JDKs, but MockK does not support these yet (out of scope of issue #1788):
 * - JDK 28: no mock can be created, not even of an interface, as Objenesis 3.6 uses a method that JDK 28 disabled.
 *   Expected to pass with a release of Objenesis that has https://github.com/easymock/objenesis/pull/562.
 * - JDK 28 with `--enable-preview` (Project Valhalla, JEP 401): these are value classes, whose instances have
 *   no identity. Objenesis 3.6 cannot instantiate them, and MockK tells the matchers of a call apart by identity.
 */
class JdkValueBasedClassTest {
    interface Service {
        fun date(): LocalDate

        fun find(): Optional<String>

        fun count(): Int?

        fun accept(date: LocalDate): String

        fun acceptTwo(
            from: LocalDate,
            to: LocalDate,
        ): String

        fun acceptNumber(number: Int?): String
    }

    private val service = mockk<Service>()

    private val date = LocalDate.of(2026, 12, 29)

    @Test
    fun `JDK value-based classes as arguments`() {
        val slot = slot<LocalDate>()
        every { service.accept(capture(slot)) } returns "captured"
        every { service.accept(date) } returns "matched"
        every { service.acceptNumber(any()) } returns "any"
        every { service.acceptNumber(1000) } returns "thousand"

        assertEquals("matched", service.accept(date))
        assertEquals("captured", service.accept(date.plusDays(1)))
        assertEquals(date.plusDays(1), slot.captured)
        assertEquals("thousand", service.acceptNumber(1000))
        assertEquals("any", service.acceptNumber(1001))
    }

    // Expected with Valhalla: each matcher applies to its own argument, although the instances that stand
    // for the matchers while recording may be the same object.
    @Test
    fun `several matchers of a JDK value-based class`() {
        every { service.acceptTwo(any(), any()) } returns "any"
        every { service.acceptTwo(any(), date) } returns "matched"

        assertEquals("matched", service.acceptTwo(date.minusDays(1), date))
        assertEquals("any", service.acceptTwo(date, date.plusDays(1)))
        verify(exactly = 1) { service.acceptTwo(any(), date) }
    }

    @Test
    fun `JDK value-based classes as return values`() {
        every { service.date() } returns date
        every { service.find() } returns Optional.of("found")
        every { service.count() } returns 1000

        assertEquals(date, service.date())
        assertEquals("found", service.find().get())
        assertEquals(1000, service.count())
    }
}
