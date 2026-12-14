plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.italo.legendatradutor"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.italo.legendatradutor"
        minSdk = 26
        targetSdk = 34
        // Cada build do GitHub Actions ganha um número maior, para o Android aceitar a atualização.
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "0.1." + (System.getenv("GITHUB_RUN_NUMBER") ?: "0")
        // Só celulares ARM 64 bits (todos os atuais, incluindo o Poco X7): APK menor.
        ndk {
            abiFilters += "arm64-v8a"
            // Nos testes no emulador do GitHub (x86_64), inclui também essa arquitetura.
            if (project.hasProperty("includeX86")) abiFilters += "x86_64"
        }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures { buildConfig = true }

    // "leve": instala direto pelo navegador. "completo": tem acessibilidade e controle do player
    // (o Play Protect no Brasil bloqueia isso vindo do navegador; instale pelo computador).
    flavorDimensions += "tipo"
    productFlavors {
        create("leve") {
            dimension = "tipo"
            buildConfigField("boolean", "COMPLETO", "false")
        }
        create("completo") {
            dimension = "tipo"
            buildConfigField("boolean", "COMPLETO", "true")
        }
    }

    signingConfigs {
        getByName("debug") {
            // Chave fixa: assim cada APK novo instala por cima do anterior.
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging {
        jniLibs { useLegacyPackaging = true }
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    // OCR no próprio celular (modelo embutido no APK, funciona offline)
    implementation("com.google.mlkit:text-recognition:16.0.1")
    // Tradução no próprio celular (baixa o modelo EN->PT uma vez, depois é offline)
    implementation("com.google.mlkit:translate:17.0.3")
    // IA no próprio celular (Gemma 4 E2B via LiteRT-LM), para explicar gírias e expressões
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.19.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    testImplementation("junit:junit:4.13.2")

    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
    androidTestImplementation("junit:junit:4.13.2")
}
