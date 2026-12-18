import org.jetbrains.kotlin.gradle.dsl.JvmTarget
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.jassas.webtemplate"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.jassas.webapp"
        minSdk = 21
        targetSdk = 29
        versionCode = 1
        versionName = "1.0"
    }
    buildTypes { release { isMinifyEnabled = false; signingConfig = null } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }
}
val generateIcons by tasks.registering {
    doLast {
        val sizes = mapOf("mdpi" to 48,"hdpi" to 72,"xhdpi" to 96,"xxhdpi" to 144,"xxxhdpi" to 192)
        sizes.forEach { (dpi, size) ->
            val img = java.awt.image.BufferedImage(size, size, java.awt.image.BufferedImage.TYPE_INT_ARGB)
            val g = img.createGraphics()
            g.color = java.awt.Color(0x07,0x14,0x26); g.fillRoundRect(0,0,size,size,size/5,size/5)
            g.color = java.awt.Color(0xFF,0xC8,0x57)
            g.font = java.awt.Font("SansSerif", java.awt.Font.BOLD, size*3/5)
            val fm = g.fontMetrics
            g.drawString("J",(size-fm.stringWidth("J"))/2,(size-fm.height)/2+fm.ascent)
            g.dispose()
            val dir = file("src/main/res/mipmap-$dpi").apply { mkdirs() }
            javax.imageio.ImageIO.write(img,"png",java.io.File(dir,"ic_launcher.png"))
        }
    }
}
tasks.named("preBuild") { dependsOn(generateIcons) }
