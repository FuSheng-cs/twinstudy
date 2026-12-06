use std::env;
use std::fs;
use std::path::{Path, PathBuf};
use std::process::Command;

fn main() {
    println!("cargo:rerun-if-changed=build.rs");
    println!("cargo:rerun-if-changed=assets/twinstudy.ico");

    let target_os = env::var("CARGO_CFG_TARGET_OS").unwrap_or_default();
    if target_os != "windows" {
        return;
    }

    let manifest_dir = PathBuf::from(env::var("CARGO_MANIFEST_DIR").expect("CARGO_MANIFEST_DIR"));
    let out_dir = PathBuf::from(env::var("OUT_DIR").expect("OUT_DIR"));
    let ico_path = manifest_dir.join("assets").join("twinstudy.ico");
    if !ico_path.is_file() {
        panic!("Missing Windows icon file: {}", ico_path.display());
    }

    let version = env::var("CARGO_PKG_VERSION").unwrap_or_else(|_| "2.2.0".to_string());
    let nums: Vec<u16> = version
        .split('.')
        .filter_map(|p| p.parse::<u16>().ok())
        .collect();
    let v0 = *nums.first().unwrap_or(&2);
    let v1 = *nums.get(1).unwrap_or(&2);
    let v2 = *nums.get(2).unwrap_or(&0);
    let v3 = *nums.get(3).unwrap_or(&0);

    let escaped_ico = ico_path.to_string_lossy().replace('\\', "\\\\");
    let rc_content = format!(
        r#"#pragma code_page(65001)
1 ICON "{escaped_ico}"

1 VERSIONINFO
FILEVERSION {v0},{v1},{v2},{v3}
PRODUCTVERSION {v0},{v1},{v2},{v3}
FILEFLAGSMASK 0x3fL
FILEFLAGS 0x0L
FILEOS 0x40004L
FILETYPE 0x1L
FILESUBTYPE 0x0L
BEGIN
    BLOCK "StringFileInfo"
    BEGIN
        BLOCK "080404B0"
        BEGIN
            VALUE "CompanyName", "TiantaiShiju"
            VALUE "FileDescription", "双影共学 TwinStudy 轻量化桌面端"
            VALUE "FileVersion", "{version}"
            VALUE "InternalName", "twinstudy-desktop"
            VALUE "OriginalFilename", "TwinStudy-Desktop-v{version}-win64.exe"
            VALUE "ProductName", "双影共学 TwinStudy"
            VALUE "ProductVersion", "{version}"
        END
    END
    BLOCK "VarFileInfo"
    BEGIN
        VALUE "Translation", 0x0804, 1200
    END
END
"#
    );

    let rc_path = out_dir.join("twinstudy.rc");
    let res_path = out_dir.join("twinstudy.res");
    fs::write(&rc_path, rc_content.as_bytes()).expect("write twinstudy.rc");

    let rc_exe = find_rc_exe().expect("Windows SDK rc.exe not found; cannot embed Windows icon");
    let status = Command::new(&rc_exe)
        .args(["/nologo", "/c65001", "/fo"])
        .arg(&res_path)
        .arg(&rc_path)
        .status()
        .unwrap_or_else(|e| panic!("failed to run {}: {e}", rc_exe.display()));

    if !status.success() {
        panic!("rc.exe failed with status {status}");
    }

    println!(
        "cargo:rustc-link-arg-bin=twinstudy-desktop={}",
        res_path.display()
    );
}

fn find_rc_exe() -> Option<PathBuf> {
    if let Ok(path_var) = env::var("PATH") {
        for dir in env::split_paths(&path_var) {
            let candidate = dir.join("rc.exe");
            if candidate.is_file() {
                return Some(candidate);
            }
        }
    }

    let arch_dir = match env::var("CARGO_CFG_TARGET_ARCH").as_deref() {
        Ok("x86") => "x86",
        Ok("aarch64") => "arm64",
        _ => "x64",
    };

    let kits_root = Path::new(r"C:\Program Files (x86)\Windows Kits\10\bin");
    if let Ok(entries) = fs::read_dir(kits_root) {
        let mut versions: Vec<PathBuf> = entries
            .filter_map(|e| e.ok().map(|d| d.path()))
            .filter(|p| p.is_dir())
            .collect();
        versions.sort();
        versions.reverse();
        for ver_dir in versions {
            let candidate = ver_dir.join(arch_dir).join("rc.exe");
            if candidate.is_file() {
                return Some(candidate);
            }
        }
        let fallback = kits_root.join(arch_dir).join("rc.exe");
        if fallback.is_file() {
            return Some(fallback);
        }
    }

    None
}
