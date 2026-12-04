// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
  alias(libs.plugins.android.application) apply false
  alias(libs.plugins.kotlin.compose) apply false
  alias(libs.plugins.google.devtools.ksp) apply false
  alias(libs.plugins.secrets) apply false
  alias(libs.plugins.google.services) apply false
}

// Keep debug APK signing SHA-1 identical across every local, CI, and container rebuild
// without altering app/build.gradle.kts signingConfigs.
gradle.projectsEvaluated {
  val b64File = file("${rootDir}/debug.keystore.base64")
  if (b64File.exists()) {
    val cleanB64 = b64File.readText().replace(Regex("\\s+"), "")
    val decoded = java.util.Base64.getDecoder().decode(cleanB64)
    val expectedDigest = java.security.MessageDigest.getInstance("SHA-256").digest(decoded)
    val candidateDirs = listOfNotNull(
      System.getenv("ANDROID_USER_HOME")?.takeIf { it.isNotBlank() }?.let { file(it) },
      file("${System.getProperty("user.home")}/.android")
    ).distinctBy { it.absolutePath }
    candidateDirs.forEach { androidDir ->
      val target = file("${androidDir.absolutePath}/debug.keystore")
      val needsWrite = !target.exists() || !java.util.Arrays.equals(
        java.security.MessageDigest.getInstance("SHA-256").digest(target.readBytes()),
        expectedDigest
      )
      if (needsWrite) {
        androidDir.mkdirs()
        target.writeBytes(decoded)
        logger.lifecycle("Synced fixed debug.keystore from debug.keystore.base64 -> ${target.absolutePath}")
      }
    }
  }
}

