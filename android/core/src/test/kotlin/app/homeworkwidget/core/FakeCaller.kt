package app.homeworkwidget.core

const val NOW = 1765872000L
const val H = 3600L
const val D = 86400L
const val SITE = "https://buelearning.hkbu.edu.hk"

/** The shared fixtures (exported from core/test/fixtures.js) with the constants the tests use. */
fun fakeCaller(now: Long = NOW): FixtureCaller =
    FixtureCaller(FixtureCaller::class.java.getResource("/fixtures.json")!!.readText(), now)
