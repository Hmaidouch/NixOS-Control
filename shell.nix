{ pkgs ? import <nixpkgs> {} }:

pkgs.mkShell {
  buildInputs = [
    pkgs.temurin-bin-25
    pkgs.git
    pkgs.curl
    pkgs.jq
  ];

  shellHook = ''
    export JAVA_HOME="${pkgs.temurin-bin-25}"
    export PATH="${pkgs.temurin-bin-25}/bin:$PATH"
  '';
}
