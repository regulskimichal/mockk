package io.mockk.fullvalue

import io.mockk.MockKException
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.spyk
import io.mockk.verify
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.assertThrows
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Full value classes are no wrappers of a single value: MockK handles them like data classes, while
 * it still unboxes the inline (`@JvmInline`) ones.
 * See: https://github.com/mockk/mockk/issues/1788
 *
 * The classes are compiled to regular class files. MockK does not support these cases yet, for which the
 * same results are expected unless a test says otherwise:
 * - JDK 28: no mock can be created, not even of an interface, as Objenesis 3.6 uses a method that JDK 28 disabled.
 *   Expected to pass with a release of Objenesis that has https://github.com/easymock/objenesis/pull/562.
 * - Project Valhalla (JEP 401, `-Xvalhalla-value-classes` and `--enable-preview` on JDK 28): the instances have
 *   no identity, but MockK tells mocks, and the matchers of a call, apart by identity.
 */
class FullValueClassTest {
    value class Point(
        val x: Int,
        val y: Int,
    )

    value class Person(
        val name: String,
        val age: Int,
    )

    /** Has one property, like an inline class, but is not annotated with `@JvmInline`. */
    value class Single(
        val value: Int,
    )

    value class Positive(
        val value: Int,
        val label: String,
    ) {
        init {
            require(value > 0 && label == "positive")
        }
    }

    @JvmInline
    value class Id(
        val value: Int,
    )

    @JvmInline
    value class Location(
        val point: Point,
    )

    value class Tagged(
        val id: Id,
        val point: Point,
    )

    value class Box<T>(
        val content: T,
        val size: Int,
    )

    sealed interface Response

    value class Found(
        val name: String,
        val age: Int,
    ) : Response

    value object Unknown : Response

    sealed interface Switch

    value object On : Switch

    value object Off : Switch

    abstract value class Shape {
        abstract fun area(): Int
    }

    value class Rectangle(
        val a: Int,
        val b: Int,
    ) : Shape() {
        override fun area() = a * b
    }

    interface Service {
        val origin: Point

        fun accept(point: Point): String

        fun acceptNullable(point: Point?): String

        fun acceptAny(value: Any): String

        fun acceptTwo(
            first: Point,
            second: Point,
        ): String

        fun acceptSingle(single: Single): String

        fun acceptPositive(
            first: Positive,
            second: Positive,
        ): String

        fun acceptId(id: Id): String

        fun acceptLocation(location: Location): String

        fun acceptTagged(tagged: Tagged): String

        fun acceptResponse(response: Response): String

        fun acceptSwitches(
            first: Switch,
            second: Switch,
        ): String

        fun acceptList(points: List<Point>): String

        fun acceptShape(shape: Shape): String

        fun acceptAll(vararg points: Point): String

        fun loadPerson(): Person

        fun findPerson(): Person?

        fun loadSingle(): Single

        fun loadId(): Id

        fun loadLocation(): Location

        fun loadTagged(): Tagged

        fun loadBox(): Box<String>

        fun loadResponse(): Response

        fun loadShape(): Shape

        suspend fun transform(point: Point): Point
    }

    interface Repository<T> {
        fun save(entity: T): T
    }

    class RealService {
        fun move(point: Point) = Point(point.x + 1, point.y + 1)

        fun locate(location: Location) = Location(Point(location.point.y, location.point.x))
    }

    private val service = mockk<Service>()

    @Test
    fun `stub matches only an equal argument`() {
        every { service.accept(Point(1, 2)) } returns "matched"

        assertEquals("matched", service.accept(Point(1, 2)))
        assertThrows<MockKException> { service.accept(Point(1, 999)) }
    }

    @Test
    fun `verify matches only an equal argument`() {
        val service = mockk<Service>(relaxed = true)

        service.accept(Point(1, 999))

        verify(exactly = 0) { service.accept(Point(1, 2)) }
        verify(exactly = 1) { service.accept(Point(1, 999)) }
        assertThrows<AssertionError> { verify { service.accept(Point(1, 2)) } }
    }

    @Test
    fun `class with one property is not its property`() {
        every { service.acceptSingle(Single(1)) } returns "single"
        every { service.acceptAny(Single(1)) } returns "any"

        assertEquals("single", service.acceptSingle(Single(1)))
        assertEquals("any", service.acceptAny(Single(1)))
        assertThrows<MockKException> { service.acceptSingle(Single(2)) }
        assertThrows<MockKException> { service.acceptAny(1) }
    }

    @Test
    fun `nullable argument`() {
        every { service.acceptNullable(null) } returns "null"
        every { service.acceptNullable(Point(1, 2)) } returns "point"

        assertEquals("null", service.acceptNullable(null))
        assertEquals("point", service.acceptNullable(Point(1, 2)))
        assertThrows<MockKException> { service.acceptNullable(Point(1, 3)) }
    }

    @Test
    fun `vararg arguments`() {
        every { service.acceptAll(Point(1, 2), Point(3, 4)) } returns "two"

        assertEquals("two", service.acceptAll(Point(1, 2), Point(3, 4)))
        assertThrows<MockKException> { service.acceptAll(Point(1, 2), Point(3, 5)) }
    }

    @Test
    fun `returned instance is unchanged`() {
        every { service.loadPerson() } returns Person("a", 1)
        every { service.loadSingle() } returns Single(5)
        every { service.loadBox() } returns Box("content", 7)
        every { service.origin } returns Point(3, 4)

        assertEquals(Person("a", 1), service.loadPerson())
        assertEquals(Single(5), service.loadSingle())
        assertEquals(Box("content", 7), service.loadBox())
        assertEquals(Point(3, 4), service.origin)
    }

    @Test
    fun `nullable return type`() {
        every { service.findPerson() } returns null andThen Person("a", 1)

        assertNull(service.findPerson())
        assertEquals(Person("a", 1), service.findPerson())
    }

    @Test
    fun `slot captures the instance`() {
        val slot = slot<Point>()
        every { service.accept(capture(slot)) } returns "ok"

        assertEquals("ok", service.accept(Point(1, 2)))
        assertEquals(Point(1, 2), slot.captured)
    }

    @Test
    fun `list captures all instances`() {
        val points = mutableListOf<Point>()
        every { service.accept(capture(points)) } returns "ok"

        service.accept(Point(1, 2))
        service.accept(Point(1, 3))

        assertEquals(listOf(Point(1, 2), Point(1, 3)), points)
    }

    @Test
    fun `matchers get the instance`() {
        every { service.accept(any()) } returns "any"
        every { service.accept(match { it.y > 10 }) } returns "match"

        assertEquals("any", service.accept(Point(1, 2)))
        assertEquals("match", service.accept(Point(1, 11)))
    }

    // Expected with Valhalla: each matcher applies to its own argument, although the instances that stand
    // for the matchers while recording may be the same object.
    @Test
    fun `several matchers of the same type in one call`() {
        val first = slot<Point>()
        val second = slot<Point>()
        every { service.acceptTwo(capture(first), capture(second)) } returns "captured"

        assertEquals("captured", service.acceptTwo(Point(1, 2), Point(3, 4)))
        assertEquals(Point(1, 2), first.captured)
        assertEquals(Point(3, 4), second.captured)

        every { service.acceptTwo(any(), eq(Point(5, 6))) } returns "mixed"
        assertEquals("mixed", service.acceptTwo(Point(1, 2), Point(5, 6)))
    }

    @Test
    fun `matcher of a class that validates its properties`() {
        every { service.acceptPositive(any(), Positive(2, "positive")) } returns "ok"

        assertEquals("ok", service.acceptPositive(Positive(1, "positive"), Positive(2, "positive")))
        assertThrows<MockKException> { service.acceptPositive(Positive(1, "positive"), Positive(3, "positive")) }
    }

    @Test
    fun `answer reads the argument`() {
        every { service.accept(any()) } answers { firstArg<Point>().let { "${it.x},${it.y}" } }

        assertEquals("1,2", service.accept(Point(1, 2)))
    }

    @Test
    fun `inline classes are still unboxed`() {
        val slot = slot<Id>()
        every { service.acceptId(capture(slot)) } returns "captured"
        every { service.acceptId(Id(1)) } returns "one"
        every { service.loadId() } returns Id(7)

        assertEquals("one", service.acceptId(Id(1)))
        assertEquals("captured", service.acceptId(Id(2)))
        assertEquals(Id(2), slot.captured)
        assertEquals(Id(7), service.loadId())
    }

    @Test
    fun `inline class over a full value class`() {
        val slot = slot<Location>()
        every { service.acceptLocation(capture(slot)) } returns "captured"
        every { service.acceptLocation(Location(Point(1, 2))) } returns "matched"
        every { service.loadLocation() } returns Location(Point(3, 4))

        assertEquals("matched", service.acceptLocation(Location(Point(1, 2))))
        assertEquals("captured", service.acceptLocation(Location(Point(1, 3))))
        assertEquals(Location(Point(1, 3)), slot.captured)
        assertEquals(Location(Point(3, 4)), service.loadLocation())
    }

    @Test
    fun `full value class with an inline class property`() {
        every { service.acceptTagged(any()) } returns "any"
        every { service.acceptTagged(Tagged(Id(1), Point(1, 2))) } returns "matched"
        every { service.loadTagged() } returns Tagged(Id(2), Point(3, 4))

        assertEquals("matched", service.acceptTagged(Tagged(Id(1), Point(1, 2))))
        assertEquals("any", service.acceptTagged(Tagged(Id(2), Point(1, 2))))
        assertEquals(Tagged(Id(2), Point(3, 4)), service.loadTagged())
    }

    @Test
    fun `sealed interface with a value object`() {
        every { service.acceptResponse(any()) } returns "any"
        every { service.acceptResponse(Unknown) } returns "unknown"
        every { service.loadResponse() } returns Unknown andThen Found("a", 1)

        assertEquals("unknown", service.acceptResponse(Unknown))
        assertEquals("any", service.acceptResponse(Found("a", 1)))
        assertEquals(Unknown, service.loadResponse())
        assertEquals(Found("a", 1), service.loadResponse())
    }

    // Expected with Valhalla: the same, although another allocated instance of a `value object` is the same
    // object as the singleton, so a matcher cannot be told apart from the constant by identity.
    @Test
    fun `value objects as arguments`() {
        every { service.acceptSwitches(On, Off) } returns "on, off"
        every { service.acceptSwitches(any(), On) } returns "any, on"
        every { service.acceptAny(On) } returns "on"
        val capturing = mockk<Service>()
        val second = slot<Switch>()
        every { capturing.acceptSwitches(On, capture(second)) } returns "captured"

        assertEquals("captured", capturing.acceptSwitches(On, Off))
        assertEquals(Off, second.captured)
        assertThrows<MockKException> { capturing.acceptSwitches(Off, On) }
        assertEquals("on, off", service.acceptSwitches(On, Off))
        assertEquals("any, on", service.acceptSwitches(On, On))
        assertEquals("any, on", service.acceptSwitches(Off, On))
        assertEquals("on", service.acceptAny(On))
        assertThrows<MockKException> { service.acceptSwitches(Off, Off) }
        assertThrows<MockKException> { service.acceptAny(Off) }
        verify(exactly = 2) { service.acceptSwitches(any(), On) }
    }

    // Expected with Valhalla: the same, see `value objects as arguments`.
    @Test
    fun `several matchers of value objects`() {
        val first = slot<Switch>()
        val second = slot<Switch>()
        every { service.acceptSwitches(capture(first), capture(second)) } returns "captured"

        assertEquals("captured", service.acceptSwitches(On, Off))
        assertEquals(On, first.captured)
        assertEquals(Off, second.captured)
    }

    // Expected with Valhalla: the same, although the constructor rejects generated values, so the instances
    // that stand for the matchers have equal (default) properties and are the same object.
    @Test
    fun `several matchers of a class that validates its properties`() {
        every { service.acceptPositive(any(), any()) } returns "any"

        assertEquals("any", service.acceptPositive(Positive(1, "positive"), Positive(2, "positive")))
    }

    @Test
    fun `instances in a collection`() {
        every { service.acceptList(listOf(Point(1, 2))) } returns "matched"

        assertEquals("matched", service.acceptList(listOf(Point(1, 2))))
        assertThrows<MockKException> { service.acceptList(listOf(Point(1, 3))) }
    }

    @Test
    fun `abstract value class`() {
        every { service.acceptShape(any()) } returns "any"
        every { service.acceptShape(Rectangle(1, 2)) } returns "matched"
        every { service.loadShape() } returns Rectangle(3, 4)

        assertEquals("matched", service.acceptShape(Rectangle(1, 2)))
        assertEquals("any", service.acceptShape(Rectangle(1, 3)))
        assertEquals(12, service.loadShape().area())
    }

    // Expected with Valhalla: the same, as an abstract value class can have subclasses with identity.
    @Test
    fun `mock of an abstract value class`() {
        val shape = mockk<Shape>()
        every { shape.area() } returns 42

        assertEquals(42, shape.area())
        verify { shape.area() }
    }

    @Test
    fun `generic argument and return type`() {
        val repository = mockk<Repository<Point>>()
        val slot = slot<Point>()
        every { repository.save(capture(slot)) } returns Point(5, 6)

        assertEquals(Point(5, 6), repository.save(Point(1, 2)))
        assertEquals(Point(1, 2), slot.captured)
    }

    @Test
    fun `suspend function`() =
        runBlocking {
            coEvery { service.transform(Point(1, 2)) } returns Point(2, 1)

            assertEquals(Point(2, 1), service.transform(Point(1, 2)))
            coVerify(exactly = 0) { service.transform(Point(1, 3)) }
            coVerify(exactly = 1) { service.transform(Point(1, 2)) }
        }

    @Test
    fun `spy calls the original`() {
        val spy = spyk(RealService())

        assertEquals(Point(2, 3), spy.move(Point(1, 2)))
        assertEquals(Location(Point(2, 1)), spy.locate(Location(Point(1, 2))))
        verify { spy.move(Point(1, 2)) }

        every { spy.move(any()) } answers { callOriginal() }
        assertEquals(Point(4, 5), spy.move(Point(3, 4)))
    }

    // Expected with Valhalla: the same, but with real instances, as a value class of the JVM cannot be mocked.
    @Test
    fun `relaxed mock returns an instance`() {
        val service = mockk<Service>(relaxed = true)

        assertEquals(0, service.origin.x)
        assertEquals("", service.loadPerson().name)
        assertEquals(0, service.loadTagged().point.y)
        assertTrue(service.loadShape().area() == 0)
    }
}
