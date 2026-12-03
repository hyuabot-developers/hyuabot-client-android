import java.util.Properties

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.apollo)
    alias(libs.plugins.composeCompiler)
}

val props = Properties()
file("../local.properties").inputStream().use { props.load(it) }

apollo {
    service("query") {
        packageName = "app.kobuggi.hyuabot"
        introspection {
            endpointUrl.set("https://api.hyuabot.app/query")
            schemaFile.set(file("src/main/graphql/schema.graphqls"))
        }
        plugin("com.apollographql.cache:normalized-cache-apollo-compiler-plugin:1.0.3")
        pluginArgument("com.apollographql.cache.packageName", packageName.get())
        mapScalar("Date", "java.time.LocalDate", "app.kobuggi.hyuabot.service.LocalDateAdapter")
        mapScalar("LocalTime", "java.time.LocalTime", "app.kobuggi.hyuabot.service.LocalTimeAdapter")
        mapScalar("DateTime", "java.time.ZonedDateTime", "app.kobuggi.hyuabot.service.ZonedDateTimeAdapter")
    }
}

android {
    namespace = "app.kobuggi.hyuabot"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    signingConfigs {
        create("config") {
            storeFile = file(props["SIGNING_KEY_FILE"]?.toString() ?: "keystore.jks")
            storePassword = props["SIGNED_STORE_PASSWORD"]?.toString() ?: "storePassword"
            keyAlias = props["SIGNED_KEY_ALIAS"]?.toString() ?: "keyAlias"
            keyPassword = props["SIGNED_KEY_PASSWORD"]?.toString() ?: "keyPassword"
        }
    }

    defaultConfig {
        applicationId = "app.kobuggi.hyuabot"
        minSdk = 33
        targetSdk = 35
        versionCode = (project.property("APP_VERSION_CODE") as String).toInt()
        versionName = project.property("APP_VERSION_NAME") as String
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("config")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    tasks.withType(JavaCompile::class.java) {
        options.compilerArgs.addAll(
            listOf(
                "-Xlint:unchecked",
                "-Xlint:deprecation",
            ),
        )
    }

    flavorDimensions.add("appType")
    productFlavors {
        create("dev") {
            dimension = "appType"
            buildConfigField("String", "API_URL", "\"https://backend.hyuabot.app\"")
        }
        create("production") {
            dimension = "appType"
            buildConfigField("String", "API_URL", "\"https://backend.hyuabot.app\"")
        }
    }

}

dependencies {

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.compose.material)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.wear.tooling.preview)
    implementation(libs.androidx.activity.compose)
    implementation(libs.splashScreen)
    implementation(libs.androidx.tiles)
    implementation(libs.androidx.tiles.material)
    implementation(libs.androidx.tiles.tooling.preview)
    implementation(libs.horologist.compose.tools)
    implementation(libs.horologist.tiles)
    implementation(libs.androidx.watchface.complications.data.source.ktx)
    // SplashScreen
    // Navigation
    implementation(libs.androidx.navigation.compose)
    // Material
    implementation(libs.materialCompose)
    // Networking
    implementation(libs.gson)
    implementation(libs.okhttp)
    implementation(libs.okhttpLogging)
    implementation(libs.apollo)
    implementation(libs.apolloNormalizedCache)
    // RXJava
    implementation(libs.rxJava)
    implementation(libs.rxAndroid)
    implementation(libs.androidx.runtime.livedata)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
    debugImplementation(libs.androidx.tiles.tooling)
}
