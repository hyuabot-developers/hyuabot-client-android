import java.util.Properties

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.kotlinKsp)
    alias(libs.plugins.hiltPlugin)
    alias(libs.plugins.apollo)
    alias(libs.plugins.secretsGradlePlugin)
    alias(libs.plugins.googleServicesPlugin)
    alias(libs.plugins.crashlyticsPlugin)
    alias(libs.plugins.kover)
}

val props = Properties()
file("../local.properties").inputStream().use { props.load(it) }

apollo {
    service("query") {
        packageName = "app.kobuggi.hyuabot"
        plugin("com.apollographql.cache:normalized-cache-apollo-compiler-plugin:1.0.3")
        pluginArgument("com.apollographql.cache.packageName", packageName.get())
        mapScalar("Date", "java.time.LocalDate", "app.kobuggi.hyuabot.service.query.LocalDateAdapter")
        mapScalar("LocalTime", "java.time.LocalTime", "app.kobuggi.hyuabot.service.query.LocalTimeAdapter")
        mapScalar("DateTime", "java.time.ZonedDateTime", "app.kobuggi.hyuabot.service.query.ZonedDateTimeAdapter")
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
        minSdk = 29
        targetSdk = 37
        versionCode = (project.property("APP_VERSION_CODE") as String).toInt()
        versionName = project.property("APP_VERSION_NAME") as String
        signingConfig = signingConfigs.getByName("config")
        manifestPlaceholders["MAP_CLIENT_ID"] = props["MAP_CLIENT_ID"]?.toString() ?: ""
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            ndk {
                debugSymbolLevel = "SYMBOL_TABLE"
            }
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("config")
        }
        debug {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("config")
        }
    }

    bundle {
        language {
            enableSplit = false
        }
    }

    buildFeatures {
        viewBinding = true
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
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

    tasks.withType(JavaCompile::class.java) {
        options.compilerArgs.addAll(
            listOf(
                "-Xlint:unchecked",
                "-Xlint:deprecation",
            ),
        )
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    // Compose
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.browser)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    testImplementation(libs.junit)
    testImplementation(libs.androidx.junit)
    testImplementation(libs.androidx.core.testing)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    // Compose recomposition measurement (Robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.test.manifest)
    // Hilt
    implementation(libs.hilt.android)
    implementation(libs.hilt.navigation.compose)
    ksp(libs.hilt.compiler)
    // Navigation
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
    // RXJava
    implementation(libs.rxJava)
    implementation(libs.rxAndroid)
    // Networking
    implementation(libs.okhttp)
    implementation(libs.okhttpLogging)
    implementation(libs.apollo)
    implementation(libs.apolloNormalizedCache)
    // Images
    implementation(libs.coilCompose)
    implementation(libs.coilOkhttp)
    // DataStore
    implementation(libs.dataStore)
    // ViewPager2
    implementation(libs.viewPager2)
    // Room
    implementation(libs.room)
    implementation(libs.roomKtx)
    ksp(libs.roomCompiler)
    // Calendar
    implementation(libs.calendar)
    // Firebase
    implementation(platform(libs.firebase))
    implementation(libs.firebaseMessaging)
    // App Check: Play Integrity everywhere; debug builds also get the debug provider (see src/debug and src/release).
    implementation(libs.firebaseAppCheckPlayIntegrity)
    debugImplementation(libs.firebaseAppCheckDebug)
    implementation(libs.firebaseAnalytics)
    implementation(libs.firebaseCrashlytics)
    // Map
    implementation(libs.naver.map)
    // SplashScreen
    implementation(libs.splashScreen)
    // SwipeRefreshLayout
    implementation(libs.swipeRefreshLayout)
    // Skeleton loading
    implementation(libs.skeletonLayout)
    // Play Services
    implementation(libs.playServicesLocation)
    // Android LiveData
    implementation(libs.lifeCycleLiveData)
    implementation(libs.lifeCycleRuntime)
    // In-App Review
    implementation(libs.playReview)
    implementation(libs.playReviewKtx)
    // App Widget
    implementation(libs.coreRemoteViews)
    // AppFunctions
    implementation(libs.appfunctions)
    ksp(libs.appfunctions.compiler)
    // ML Kit
    implementation(libs.mlkit.translate)
    // Open source notices
}

hilt {
    enableAggregatingTask = true
}

composeCompiler {
    stabilityConfigurationFiles.add(rootProject.layout.projectDirectory.file("compose-stability.conf"))
    // ./gradlew :app:assembleProductionRelease -PcomposeReports=true → app/build/compose_compiler
    if (providers.gradleProperty("composeReports").orNull == "true") {
        reportsDestination = layout.buildDirectory.dir("compose_compiler")
        metricsDestination = layout.buildDirectory.dir("compose_compiler")
    }
}

kover {
    reports {
        variant("devDebug") {
            filters {
                includes {
                    classes(
                        "app.kobuggi.hyuabot.service.query.LocalDateAdapter",
                        "app.kobuggi.hyuabot.service.query.LocalTimeAdapter",
                        "app.kobuggi.hyuabot.service.query.ZonedDateTimeAdapter",
                        "app.kobuggi.hyuabot.ui.setting.CampusSettingDialogViewModel",
                        "app.kobuggi.hyuabot.ui.setting.LanguageSettingDialogViewModel",
                        "app.kobuggi.hyuabot.ui.setting.ThemeSettingDialogViewModel",
                        "app.kobuggi.hyuabot.util.UIUtility",
                        "app.kobuggi.hyuabot.widget.WidgetMeal",
                    )
                }
            }
            verify {
                rule("logic line coverage") {
                    minBound(100)
                }
            }
        }
    }
}
