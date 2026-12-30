fn main() {
    // Android 15+ needs 16 KB aligned ELF segments (same flag as the CMake targets).
    if std::env::var("CARGO_CFG_TARGET_OS").as_deref() == Ok("android") {
        println!("cargo:rustc-cdylib-link-arg=-Wl,-z,max-page-size=16384");
    }
}