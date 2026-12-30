#!/usr/bin/env python3
"""Prepare a side-by-side Clone host APK for Reddit using APKEditor (resources/manifest only).

Keeps all host DEX files intact (-no-dex) so :patcher can apply all structural anchors
and rewrite hardcoded "com.reddit.account" strings inside DEX bytecode.
"""

import argparse
import os
import re
import shutil
import subprocess
import sys
import tempfile


OLD_PACKAGE = "com.reddit.frontpage"


def run(cmd):
    subprocess.run(cmd, check=True)


def resize_png(src, dst, size):
    os.makedirs(os.path.dirname(dst), exist_ok=True)
    run(["sips", "-z", str(size), str(size), src, "--out", dst])


def replace_xml_string(strings_path, name, value):
    with open(strings_path, encoding="utf-8") as fh:
        content = fh.read()
    pattern = re.compile(
        r'(<string name="%s"[^>]*>)(.*?)(</string>)' % re.escape(name),
        re.S,
    )
    updated, count = pattern.subn(lambda m: m.group(1) + value + m.group(3), content, count=1)
    if count:
        with open(strings_path, "w", encoding="utf-8") as fh:
            fh.write(updated)
    return count


def prepare_clone_host(input_apk, output_apk, new_package, label, account_type, icon_path, apkeditor_jar, java_bin):
    with tempfile.TemporaryDirectory(prefix="romaddit-clone-") as tmp_dir:
        decoded = os.path.join(tmp_dir, "decoded")
        print(f"Decoding resources/manifest from {input_apk} (-dex)...")
        run([java_bin, "-Xmx4g", "-jar", apkeditor_jar, "d", "-i", input_apk, "-o", decoded, "-t", "xml", "-dex", "-f"])

        # 1. Rewrite AndroidManifest.xml package, authorities, permissions, and taskAffinity.
        manifest_path = os.path.join(decoded, "AndroidManifest.xml")
        if not os.path.isfile(manifest_path):
            raise SystemExit(f"Missing {manifest_path}")
        with open(manifest_path, encoding="utf-8") as fh:
            manifest = fh.read()

        pkg_attr = f'package="{OLD_PACKAGE}"'
        if pkg_attr not in manifest:
            raise SystemExit(f"Manifest does not contain {pkg_attr}")
        manifest = manifest.replace(pkg_attr, f'package="{new_package}"', 1)

        def repl_authority(match):
            val = match.group(1)
            if val.startswith(OLD_PACKAGE + "."):
                return f'android:authorities="{new_package}.{val[len(OLD_PACKAGE) + 1:]}"'
            return match.group(0)

        manifest = re.sub(r'android:authorities="([^"]+)"', repl_authority, manifest)
        manifest = manifest.replace(
            f'android:name="{OLD_PACKAGE}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"',
            f'android:name="{new_package}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"',
        )
        manifest = manifest.replace(
            f'android:name="{OLD_PACKAGE}.permission.',
            f'android:name="{new_package}.permission.',
        )
        manifest = manifest.replace(
            f'android:permission="{OLD_PACKAGE}.permission.',
            f'android:permission="{new_package}.permission.',
        )
        manifest = manifest.replace(
            f'android:taskAffinity="{OLD_PACKAGE}',
            f'android:taskAffinity="{new_package}',
        )
        with open(manifest_path, "w", encoding="utf-8") as fh:
            fh.write(manifest)

        # 2. Rewrite string resources for app_name, FileProvider authority, and AccountAuthenticator type.
        res_root = os.path.join(decoded, "resources")
        replacements = {
            "app_name": label,
            "provider_authority_file": f"{new_package}.provider.file",
            "account_type": account_type,
        }
        counts = {k: 0 for k in replacements}
        for base, _dirs, files in os.walk(res_root):
            if "strings.xml" not in files:
                continue
            sp = os.path.join(base, "strings.xml")
            for k, v in replacements.items():
                counts[k] += replace_xml_string(sp, k, v)
        print(f"Updated strings.xml entries: {counts}")

        # 3. Replace default launcher icons with Romaddit icon (keeps custom icon unmistakable).
        if icon_path and os.path.isfile(icon_path):
            res_pkg_root = None
            for entry in os.listdir(res_root):
                candidate = os.path.join(res_root, entry, "res")
                if os.path.isdir(candidate):
                    res_pkg_root = candidate
                    break
            if res_pkg_root:
                density_sizes = {
                    "mipmap-xhdpi": 96,
                    "mipmap-xxhdpi": 144,
                    "mipmap-xxxhdpi": 192,
                }
                for folder, size in density_sizes.items():
                    target_dir = os.path.join(res_pkg_root, folder)
                    if os.path.isdir(target_dir):
                        out_png = os.path.join(target_dir, "ic_launcher.png")
                        if os.path.exists(out_png):
                            resize_png(icon_path, out_png, size)
                adaptive_xml = os.path.join(res_pkg_root, "mipmap-anydpi-v21", "ic_launcher.xml")
                if os.path.isfile(adaptive_xml):
                    with open(adaptive_xml, "w", encoding="utf-8") as fh:
                        fh.write(
                            '<?xml version="1.0" encoding="utf-8"?>\n'
                            '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
                            '  <background android:drawable="@color/rdt_orangered" />\n'
                            '  <foreground>\n'
                            '    <inset android:drawable="@mipmap/ic_launcher" android:inset="18%" />\n'
                            '  </foreground>\n'
                            '</adaptive-icon>\n'
                        )
                print(f"Applied custom launcher icon from {icon_path}")

        # 4. Rebuild host APK with APKEditor.
        os.makedirs(os.path.dirname(os.path.abspath(output_apk)), exist_ok=True)
        if os.path.exists(output_apk):
            os.remove(output_apk)
        print(f"Rebuilding clone host APK to {output_apk}...")
        run([java_bin, "-Xmx4g", "-jar", apkeditor_jar, "b", "-i", decoded, "-o", output_apk, "-f"])


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("input_apk")
    parser.add_argument("output_apk")
    parser.add_argument("--package", default="com.romaddit.clone")
    parser.add_argument("--label", default="Romaddit Clone")
    parser.add_argument("--account-type", default="com.romaddit.clone.account")
    parser.add_argument("--icon", default="site/assets/app-icon.png")
    parser.add_argument("--apkeditor", default="tools/APKEditor.jar")
    args = parser.parse_args()

    java_home = os.environ.get("JAVA_HOME", "")
    java_bin = os.path.join(java_home, "bin", "java") if java_home else (shutil.which("java") or "java")
    if not os.path.isfile(args.apkeditor):
        raise SystemExit(f"Missing APKEditor jar: {args.apkeditor}")

    prepare_clone_host(
        input_apk=args.input_apk,
        output_apk=args.output_apk,
        new_package=args.package,
        label=args.label,
        account_type=args.account_type,
        icon_path=args.icon,
        apkeditor_jar=args.apkeditor,
        java_bin=java_bin,
    )


if __name__ == "__main__":
    main()
