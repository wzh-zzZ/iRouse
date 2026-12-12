package app.irouse.android

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReleaseTest {
    private val asset = """{"name":"iRouse-1.8.0.apk","size":117,"state":"uploaded","digest":"sha256:${"e".repeat(64)}"}"""
    private fun json(assets: String = asset) =
        JSONObject("""{"tag_name":"v1.8.0","draft":false,"prerelease":false,"assets":[$assets]}""")

    @Test fun onlyOneMatchingStableAsset() {
        assertEquals("1.8.0", GithubRelease.parse(json(), "1.7.0")?.version)
        assertNull(GithubRelease.parse(json(), "1.8.0"))
        assertNull(GithubRelease.parse(json(), "1.9.0"))
        for (response in listOf(json().put("draft", true), json().put("prerelease", true),
            json(""), json("$asset,$asset"), json(asset.replace("iRouse", "different")),
            json(asset.replace("uploaded", "starter")), json(asset.replace("digest", "url")))) {
            assertTrue(runCatching { GithubRelease.parse(response, "1.7.0") }.isFailure)
        }
    }
}
