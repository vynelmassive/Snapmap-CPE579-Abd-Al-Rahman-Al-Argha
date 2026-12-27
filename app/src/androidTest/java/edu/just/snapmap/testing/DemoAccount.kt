package edu.just.snapmap.testing

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assume.assumeTrue

object DemoAccount {
    private val args get() = InstrumentationRegistry.getArguments()
    val email: String? get() = args.getString("demoEmail")
    val password: String? get() = args.getString("demoPassword")

    fun require(): Pair<String, String> {
        val e = email
        val p = password
        assumeTrue("demo account not configured in local.properties", !e.isNullOrBlank() && !p.isNullOrBlank())
        return e!! to p!!
    }
}
