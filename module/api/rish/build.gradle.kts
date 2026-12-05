plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "rikka.rish"

    defaultConfig {
        ndk {
            abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
        }
        externalNativeBuild {
            cmake {
                arguments += listOf("-DANDROID_STL=c++_static")
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = (findProperty("sui.cmakeVersion") as? String)
                ?: System.getProperty("sui.cmakeVersion")
                ?: "3.31.0+"
        }
    }
}

dependencies {
    implementation(project(":api"))
    implementation(libs.androidx.annotation)
}

extra["publishLibrary"] = false
extra["POM_NAME"] = "RISH"
extra["POM_DESCRIPTION"] = "RISH"
