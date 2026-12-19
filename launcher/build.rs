use std::path::{Path, PathBuf};
use std::process::Command;

/// The Corvid icon goes into the exe, so Explorer, shortcuts, the taskbar and the uninstall list show it.
fn main() {
    println!("cargo:rerun-if-changed=art/corvid.rc");
    println!("cargo:rerun-if-changed=art/icon.ico");
    if std::env::var("CARGO_CFG_TARGET_ENV").as_deref() != Ok("msvc") {
        return;
    }
    let rc = resource_compiler().expect("rc.exe not found: install the Windows SDK or set RC to its path");
    let out = PathBuf::from(std::env::var("OUT_DIR").unwrap()).join("corvid.res");
    let status = Command::new(&rc).arg("/nologo").arg("/fo").arg(&out).arg("art/corvid.rc").status().expect("running rc.exe");
    assert!(status.success(), "rc.exe failed");
    println!("cargo:rustc-link-arg-bins={}", out.display());
}

fn resource_compiler() -> Option<PathBuf> {
    if let Ok(rc) = std::env::var("RC") {
        return Some(PathBuf::from(rc));
    }
    let kits = Path::new(r"C:\Program Files (x86)\Windows Kits\10\bin");
    let mut versions: Vec<PathBuf> = std::fs::read_dir(kits).ok()?.flatten().map(|e| e.path()).collect();
    versions.sort();
    versions.into_iter().rev().map(|v| v.join(r"x64\rc.exe")).find(|rc| rc.exists())
}
