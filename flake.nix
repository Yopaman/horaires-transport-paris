{
  description = "Horaires Transports — Android build environment (JDK 21 + Android SDK)";

  inputs.nixpkgs.url = "github:NixOS/nixpkgs/nixos-unstable";

  outputs = { self, nixpkgs }:
    let
      system = "x86_64-linux";
      pkgs = import nixpkgs {
        inherit system;
        config = {
          allowUnfree = true;
          android_sdk.accept_license = true;
        };
      };

      buildToolsVersion = "37.0.0";

      androidComposition = pkgs.androidenv.composeAndroidPackages {
        platformVersions = [ "37.1" "37.0" "36" ];
        buildToolsVersions = [ buildToolsVersion "36.0.0" ];
        includeEmulator = false;
        includeSystemImages = false;
        includeNDK = false;
      };
      androidSdk = androidComposition.androidsdk;
      sdkRoot = "${androidSdk}/libexec/android-sdk";

      # Same SDK plus emulator + an x86_64 system image, for `nix develop .#emulator`.
      emulatorSdk = (pkgs.androidenv.composeAndroidPackages {
        platformVersions = [ "37.1" "37.0" "36" ];
        buildToolsVersions = [ buildToolsVersion "36.0.0" ];
        includeEmulator = true;
        includeSystemImages = true;
        systemImageTypes = [ "google_apis" ];
        abiVersions = [ "x86_64" ];
        includeNDK = false;
      }).androidsdk;

      mkAndroidShell = sdk:
        let root = "${sdk}/libexec/android-sdk"; in
        pkgs.mkShell {
          packages = [ pkgs.jdk21 sdk ];

          JAVA_HOME = "${pkgs.jdk21}";
          ANDROID_HOME = root;
          ANDROID_SDK_ROOT = root;

          # The SDK lives in the read-only nix store, so AGP can't auto-download anything into
          # it, and the aapt2 that AGP fetches from Maven is dynamically linked (won't run on
          # NixOS): point AGP at the nix-provided aapt2 instead.
          GRADLE_OPTS = builtins.concatStringsSep " " [
            "-Dorg.gradle.daemon=false"
            "-Dorg.gradle.project.android.aapt2FromMavenOverride=${root}/build-tools/${buildToolsVersion}/aapt2"
          ];
        };
    in
    {
      devShells.${system} = {
        default = mkAndroidShell androidSdk;
        emulator = mkAndroidShell emulatorSdk;
      };
    };
}
