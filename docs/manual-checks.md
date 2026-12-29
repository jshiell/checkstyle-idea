# Manual checks

## Network DTD message with Checkstyle 14.6.0 (plan 3) - not verified

- **Check:** a scan with a rules file whose DTD needs the network shows a readable message.
- **Steps:** `./gradlew runIde`; select Checkstyle 14.6.0; add a rules file whose `DOCTYPE` is
  `<!DOCTYPE module SYSTEM "http://127.0.0.1:1/configuration_1_3.dtd">`; make it active and scan a Java file.
- **Expected:** a parse-failed message saying the external DTD is not allowed and naming
  `checkstyle.enableExternalDtdLoad`, not an "internal error" report.
