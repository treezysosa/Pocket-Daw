plugins { kotlin("jvm") }
kotlin { jvmToolchain(17) }
dependencies { testImplementation(kotlin("test-junit")) }
dependencies { implementation("de.sciss:jump3r:1.0.5") }
