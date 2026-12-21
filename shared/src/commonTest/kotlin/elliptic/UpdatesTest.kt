package elliptic

import kotlin.test.*

class UpdatesTest {
    @Test fun comparesStableVersionsNumerically() {
        assertTrue(Updates.newer("v0.7.10","0.7.9"))
        assertTrue(Updates.newer("v0.10.0","0.9.9"))
        assertFalse(Updates.newer("v0.7.1","0.7.1"))
        assertFalse(Updates.newer("v0.7.0","0.7.1"))
        assertFalse(Updates.newer("v0.8.0-beta","0.7.1"))
        assertNull(Updates.version("../../other"))
    }
    @Test fun acceptsOnlyStableReleaseMetadata() {
        Updates.receive("""{"tag_name":"v0.8.0","draft":false,"prerelease":false}""","0.7.1")
        assertEquals("v0.8.0",Updates.status.value.available)
        Updates.receive("""{"tag_name":"v0.8.0","prerelease":true}""","0.7.1")
        assertNull(Updates.status.value.available)
        Updates.receive("""{"tag_name":"v0.7.1"}""","0.7.1")
        assertNull(Updates.status.value.available)
    }
}
