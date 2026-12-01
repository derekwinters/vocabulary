"""Unit tests for the release-signature gate (docs/adr/0002).

Android only installs an update when the new APK is signed by the same certificate as the
installed one. `verify_release_signature.py` runs before any release-signed APK is uploaded or
attached and fails unless the APK carries exactly one non-debug certificate, which must also equal
the pin from the optional `ANDROID_KEYSTORE_SHA256` secret when that is set. These tests need no
Android SDK, no keystore and no APK. Ported from derekwinters/chores-web-android.

The single-signer apksigner transcripts are captured, not written. The release AAB goes through
`jarsigner` and `keytool` instead, and all of its transcripts are captured. See `fixtures/README.md`.
"""

import os
import subprocess
import sys
import unittest
from contextlib import redirect_stdout
from datetime import datetime, timezone
from io import StringIO
from unittest import mock

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

import verify_release_signature as gate  # noqa: E402

FIXTURES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "fixtures")


def _fixture(name):
    with open(os.path.join(FIXTURES, name), encoding="utf-8") as handle:
        return handle.read()


# Real output, captured with the exact flags the gate passes (`--print-certs`, no `--verbose`).
NON_VERBOSE_OUTPUT = _fixture("apksigner-verify-print-certs-nonverbose.txt")
VERBOSE_OUTPUT = _fixture("apksigner-verify-print-certs-verbose.txt")
SCHEME_SIGNER_OUTPUT = _fixture("apksigner-verify-print-certs-verbose-scheme-signer.txt")

FIXTURE_SHA256 = "10d315258da7c4c4830814ae6f876e84145f2195cfb077bc0bb04e3df0a61ed8"
FIXTURE_DN = "CN=Doggiehood Release, O=Derek Winters, L=Somewhere, C=US"
SCHEME_FIXTURE_SHA256 = "2f596b227b890f5fcec72c176f0e325623e6261f00ddb102c4f936e9da108e09"

# The pin in keytool's form: uppercase, colon-separated.
FIXTURE_SHA256_KEYTOOL = ":".join(
    FIXTURE_SHA256[i:i + 2] for i in range(0, len(FIXTURE_SHA256), 2)).upper()

OTHER_SHA256 = "ab" * 32
DEBUG_SHA256 = "cd" * 32

# Hand-written: a debug-signed APK and a two-key APK could not be captured.
DEBUG_OUTPUT = (
    "Signer #1 certificate DN: C=US, O=Android, CN=Android Debug\n"
    "Signer #1 certificate SHA-256 digest: {0}\n"
    "Signer #1 certificate SHA-1 digest: {1}\n"
    "Signer #1 certificate MD5 digest: {2}\n".format(DEBUG_SHA256, "ef" * 20, "01" * 16))

TWO_SIGNER_OUTPUT = (
    NON_VERBOSE_OUTPUT
    + "Signer #2 certificate DN: CN=Someone Else\n"
    + "Signer #2 certificate SHA-256 digest: {0}\n".format(OTHER_SHA256))


class NormalizeFingerprintTests(unittest.TestCase):

    def test_apksigner_bare_lowercase_hex_is_unchanged(self):
        self.assertEqual(gate.normalize_fingerprint(FIXTURE_SHA256), FIXTURE_SHA256)

    def test_keytool_colon_uppercase_form_normalizes(self):
        self.assertEqual(gate.normalize_fingerprint(FIXTURE_SHA256_KEYTOOL), FIXTURE_SHA256)

    def test_a_sha256_label_and_whitespace_are_ignored(self):
        self.assertEqual(
            gate.normalize_fingerprint("  SHA256: {0}\n".format(FIXTURE_SHA256_KEYTOOL)),
            FIXTURE_SHA256)

    def test_wrong_length_is_rejected(self):
        with self.assertRaises(gate.MalformedFingerprint):
            gate.normalize_fingerprint("ab" * 20)  # a SHA-1, not a SHA-256

    def test_non_hex_is_rejected(self):
        with self.assertRaises(gate.MalformedFingerprint):
            gate.normalize_fingerprint("zz" * 32)

    def test_empty_or_missing_is_rejected(self):
        for value in (None, "", "   ", "::"):
            with self.subTest(value=value), self.assertRaises(gate.MalformedFingerprint):
                gate.normalize_fingerprint(value)


class ParseApksignerCertsTests(unittest.TestCase):

    def test_reads_the_real_non_verbose_capture(self):
        signers = gate.parse_apksigner_certs(NON_VERBOSE_OUTPUT)
        self.assertEqual(len(signers), 1)
        self.assertEqual(signers[0].dn, FIXTURE_DN)
        self.assertEqual(signers[0].sha256, FIXTURE_SHA256)
        self.assertEqual(signers[0].label, "Signer #1")

    def test_reads_the_real_verbose_capture_too(self):
        signers = gate.parse_apksigner_certs(VERBOSE_OUTPUT)
        self.assertEqual([s.sha256 for s in signers], [FIXTURE_SHA256])

    def test_reads_build_tools_35_scheme_labelled_blocks(self):
        signers = gate.parse_apksigner_certs(SCHEME_SIGNER_OUTPUT)
        self.assertEqual([s.sha256 for s in signers], [SCHEME_FIXTURE_SHA256])
        self.assertEqual(signers[0].label, "V2 Signer")

    def test_reads_the_per_sdk_range_form(self):
        text = (
            "Signer (minSdkVersion=33, maxSdkVersion=2147483647) certificate DN: CN=Chores\n"
            "Signer (minSdkVersion=33, maxSdkVersion=2147483647) certificate SHA-256 digest: "
            "{0}\n".format(FIXTURE_SHA256))
        signers = gate.parse_apksigner_certs(text)
        self.assertEqual([s.sha256 for s in signers], [FIXTURE_SHA256])

    def test_uppercase_digests_are_normalized(self):
        signers = gate.parse_apksigner_certs(NON_VERBOSE_OUTPUT.replace(
            FIXTURE_SHA256, FIXTURE_SHA256.upper()))
        self.assertEqual(signers[0].sha256, FIXTURE_SHA256)

    def test_reads_every_signer(self):
        signers = gate.parse_apksigner_certs(TWO_SIGNER_OUTPUT)
        self.assertEqual([s.sha256 for s in signers], [FIXTURE_SHA256, OTHER_SHA256])

    def test_empty_output_is_unparseable(self):
        with self.assertRaises(gate.MalformedApksignerOutput):
            gate.parse_apksigner_certs("")

    def test_an_unrecognized_line_is_unparseable_not_skipped(self):
        # A format change must fail closed, never shorten the signer list silently.
        with self.assertRaises(gate.MalformedApksignerOutput):
            gate.parse_apksigner_certs(
                NON_VERBOSE_OUTPUT + "Signer 2 has moved: CN=Someone Else\n")

    def test_a_signer_without_a_sha256_digest_is_unparseable(self):
        text = "\n".join(
            line for line in NON_VERBOSE_OUTPUT.splitlines() if "SHA-256" not in line)
        with self.assertRaises(gate.MalformedApksignerOutput):
            gate.parse_apksigner_certs(text)

    def test_a_signer_without_a_dn_is_unparseable(self):
        text = "\n".join(
            line for line in NON_VERBOSE_OUTPUT.splitlines() if "DN:" not in line)
        with self.assertRaises(gate.MalformedApksignerOutput):
            gate.parse_apksigner_certs(text)

    def test_a_declared_signer_count_that_disagrees_is_unparseable(self):
        with self.assertRaises(gate.MalformedApksignerOutput):
            gate.parse_apksigner_certs(
                VERBOSE_OUTPUT.replace("Number of signers: 1", "Number of signers: 2"))

    def test_two_certificates_for_one_signer_block_is_unparseable(self):
        with self.assertRaises(gate.MalformedApksignerOutput):
            gate.parse_apksigner_certs(
                NON_VERBOSE_OUTPUT
                + "Signer #1 certificate SHA-256 digest: {0}\n".format(OTHER_SHA256))

    def test_unparseable_errors_carry_the_raw_output(self):
        with self.assertRaises(gate.MalformedApksignerOutput) as caught:
            gate.parse_apksigner_certs("something apksigner never printed\n")
        self.assertIn("something apksigner never printed", str(caught.exception))


class AssessTests(unittest.TestCase):

    def _signers(self, text):
        return gate.parse_apksigner_certs(text)

    def test_the_pinned_certificate_passes(self):
        verdict = gate.assess(self._signers(NON_VERBOSE_OUTPUT), FIXTURE_SHA256)
        self.assertTrue(verdict.ok, verdict.reasons)

    def test_the_pin_may_be_given_in_keytool_form(self):
        verdict = gate.assess(self._signers(NON_VERBOSE_OUTPUT), FIXTURE_SHA256_KEYTOOL)
        self.assertTrue(verdict.ok, verdict.reasons)

    def test_the_scheme_labelled_capture_passes_against_its_own_certificate(self):
        verdict = gate.assess(self._signers(SCHEME_SIGNER_OUTPUT), SCHEME_FIXTURE_SHA256)
        self.assertTrue(verdict.ok, verdict.reasons)

    def test_one_certificate_reported_once_per_scheme_is_one_signer(self):
        # With v1/v2/v3 all enabled, apksigner may label one key's block once per scheme.
        text = SCHEME_SIGNER_OUTPUT + SCHEME_SIGNER_OUTPUT.split("Number of signers: 1\n")[1] \
            .replace("V2 Signer:", "V3 Signer:")
        verdict = gate.assess(self._signers(text), SCHEME_FIXTURE_SHA256)
        self.assertTrue(verdict.ok, verdict.reasons)

    def test_a_different_certificate_fails_naming_both(self):
        verdict = gate.assess(self._signers(NON_VERBOSE_OUTPUT), OTHER_SHA256)
        self.assertFalse(verdict.ok)
        joined = " ".join(verdict.reasons)
        self.assertIn(FIXTURE_SHA256, joined)
        self.assertIn(OTHER_SHA256, joined)

    def test_a_debug_key_fallback_is_named_explicitly(self):
        verdict = gate.assess(self._signers(DEBUG_OUTPUT), FIXTURE_SHA256)
        self.assertFalse(verdict.ok)
        self.assertIn("debug", " ".join(verdict.reasons).lower())
        self.assertIn("fell back", " ".join(verdict.reasons))

    def test_zero_signers_fails(self):
        verdict = gate.assess([], FIXTURE_SHA256)
        self.assertFalse(verdict.ok)
        self.assertIn("unsigned", " ".join(verdict.reasons))

    def test_an_extra_signer_fails_even_beside_the_release_key(self):
        verdict = gate.assess(self._signers(TWO_SIGNER_OUTPUT), FIXTURE_SHA256)
        self.assertFalse(verdict.ok)
        self.assertIn("2 signing certificates", " ".join(verdict.reasons))

    def test_without_a_pin_a_single_non_debug_certificate_passes(self):
        verdict = gate.assess(self._signers(NON_VERBOSE_OUTPUT), None)
        self.assertTrue(verdict.ok, verdict.reasons)

    def test_without_a_pin_a_debug_key_still_fails(self):
        verdict = gate.assess(self._signers(DEBUG_OUTPUT), None)
        self.assertFalse(verdict.ok)
        self.assertIn("fell back", " ".join(verdict.reasons))

    def test_without_a_pin_an_extra_signer_still_fails(self):
        verdict = gate.assess(self._signers(TWO_SIGNER_OUTPUT), None)
        self.assertFalse(verdict.ok)

    def test_without_a_pin_zero_signers_still_fails(self):
        self.assertFalse(gate.assess([], None).ok)

    def test_a_malformed_pin_raises_rather_than_passing(self):
        with self.assertRaises(gate.MalformedFingerprint):
            gate.assess(self._signers(NON_VERBOSE_OUTPUT), "not-a-fingerprint")


class ApksignerInvocationTests(unittest.TestCase):

    def _run(self, returncode=0, stdout=NON_VERBOSE_OUTPUT, stderr=""):
        completed = subprocess.CompletedProcess([], returncode, stdout=stdout, stderr=stderr)
        with mock.patch.object(gate.subprocess, "run", return_value=completed) as run:
            result = gate.print_certs("app.apk", apksigner="/sdk/apksigner")
        return run, result

    def test_invokes_verify_print_certs_without_verbose(self):
        # The fixtures were captured with exactly these flags; keep them in step.
        run, _ = self._run()
        self.assertEqual(
            run.call_args[0][0], ["/sdk/apksigner", "verify", "--print-certs", "app.apk"])

    def test_returns_stdout(self):
        _, result = self._run()
        self.assertEqual(result, NON_VERBOSE_OUTPUT)

    def test_a_nonzero_exit_is_a_failure(self):
        completed = subprocess.CompletedProcess(
            [], 1, stdout="", stderr="DOES NOT VERIFY\nERROR: Missing META-INF/MANIFEST.MF")
        with mock.patch.object(gate.subprocess, "run", return_value=completed):
            with self.assertRaises(gate.MalformedApksignerOutput) as caught:
                gate.print_certs("app.apk", apksigner="/sdk/apksigner")
        self.assertIn("DOES NOT VERIFY", str(caught.exception))


class FindApksignerTests(unittest.TestCase):

    def test_prefers_apksigner_on_path(self):
        with mock.patch.object(gate.shutil, "which", return_value="/usr/bin/apksigner"):
            self.assertEqual(gate.find_apksigner(), "/usr/bin/apksigner")

    def test_falls_back_to_the_newest_build_tools_by_version(self):
        found = [
            "/sdk/build-tools/9.0.0/apksigner",
            "/sdk/build-tools/36.0.0/apksigner",
            "/sdk/build-tools/35.0.1/apksigner",
        ]
        with mock.patch.object(gate.shutil, "which", return_value=None), \
                mock.patch.dict(os.environ, {"ANDROID_HOME": "/sdk"}, clear=False), \
                mock.patch.object(gate.glob, "glob", return_value=found):
            self.assertEqual(gate.find_apksigner(), "/sdk/build-tools/36.0.0/apksigner")

    def test_not_found_is_an_error(self):
        env = {k: v for k, v in os.environ.items()
               if k not in ("ANDROID_HOME", "ANDROID_SDK_ROOT")}
        with mock.patch.object(gate.shutil, "which", return_value=None), \
                mock.patch.dict(os.environ, env, clear=True):
            with self.assertRaises(OSError):
                gate.find_apksigner()


class MainTests(unittest.TestCase):
    """Exit codes and messages of the gate as the workflows call it."""

    def _main(self, outputs, argv=None, env_pin=FIXTURE_SHA256):
        env = dict(os.environ)
        env.pop(gate.EXPECTED_ENV, None)
        if env_pin is not None:
            env[gate.EXPECTED_ENV] = env_pin
        out = StringIO()
        with mock.patch.dict(os.environ, env, clear=True), \
                mock.patch.object(gate, "print_certs", side_effect=outputs), \
                redirect_stdout(out):
            code = gate.main(argv or ["app-{0}.apk".format(i) for i in range(len(outputs))])
        return code, out.getvalue()

    def test_a_correctly_signed_apk_exits_zero_and_prints_its_digest(self):
        code, out = self._main([NON_VERBOSE_OUTPUT])
        self.assertEqual(code, 0)
        self.assertIn(FIXTURE_SHA256, out)

    def test_the_pin_is_read_from_the_secret_env_var_in_keytool_form(self):
        code, _ = self._main([NON_VERBOSE_OUTPUT], env_pin=FIXTURE_SHA256_KEYTOOL)
        self.assertEqual(code, 0)

    def test_a_missing_pin_still_checks_but_does_not_compare(self):
        # The pin secret is optional here (docs/adr/0002); its absence is reported, not fatal.
        for pin in (None, "", "   "):
            with self.subTest(pin=pin):
                code, out = self._main([NON_VERBOSE_OUTPUT], env_pin=pin)
                self.assertEqual(code, 0)
                self.assertIn(gate.EXPECTED_ENV, out)
                self.assertIn(FIXTURE_SHA256, out)

    def test_a_missing_pin_does_not_let_a_debug_signed_apk_through(self):
        code, out = self._main([DEBUG_OUTPUT], env_pin=None)
        self.assertEqual(code, 1)
        self.assertIn("Android Debug", out)

    def test_a_malformed_pin_fails(self):
        code, out = self._main([NON_VERBOSE_OUTPUT], env_pin="not-a-sha256")
        self.assertEqual(code, 1)
        self.assertIn("::error", out)

    def test_a_wrongly_signed_apk_fails_with_an_error_annotation(self):
        code, out = self._main([NON_VERBOSE_OUTPUT], env_pin=OTHER_SHA256)
        self.assertEqual(code, 1)
        self.assertIn("::error title=Release signature::", out)

    def test_a_debug_signed_apk_fails_and_says_so(self):
        code, out = self._main([DEBUG_OUTPUT])
        self.assertEqual(code, 1)
        self.assertIn("Android Debug", out)

    def test_unparseable_output_fails_rather_than_passing(self):
        code, out = self._main(["nothing recognizable\n"])
        self.assertEqual(code, 1)
        self.assertIn("nothing recognizable", out)

    def test_apksigner_failure_fails(self):
        code, _ = self._main([gate.MalformedApksignerOutput("DOES NOT VERIFY")])
        self.assertEqual(code, 1)

    def test_every_apk_is_checked_and_one_bad_one_fails_the_gate(self):
        code, out = self._main([DEBUG_OUTPUT, NON_VERBOSE_OUTPUT])
        self.assertEqual(code, 1)
        self.assertIn("OK: app-1.apk", out)


# --- Android App Bundles (AAB) ------------------------------------------------
#
# An AAB carries only a JAR (v1) signature, so the gate reads it with the JDK's
# `jarsigner -verify -strict` (integrity) and `keytool -printcert -jarfile` (signer
# certificates). All of these transcripts are captured with exactly those flags from jars signed
# with throwaway keys. See `fixtures/README.md`.

KEYTOOL_SIGNED = _fixture("keytool-printcert-jarfile-signed.txt")
KEYTOOL_UNSIGNED = _fixture("keytool-printcert-jarfile-unsigned.txt")
KEYTOOL_DEBUG = _fixture("keytool-printcert-jarfile-debug.txt")
KEYTOOL_TWO_SIGNERS = _fixture("keytool-printcert-jarfile-two-signers.txt")
JARSIGNER_SIGNED = _fixture("jarsigner-verify-strict-signed.txt")
JARSIGNER_UNSIGNED = _fixture("jarsigner-verify-strict-unsigned.txt")
JARSIGNER_EXPIRED = _fixture("jarsigner-verify-strict-expired.txt")
JARSIGNER_NOT_YET_VALID = _fixture("jarsigner-verify-strict-not-yet-valid.txt")
# The real release AAB, verified in CI (JDK 17.0.20); entry list trimmed (fixtures/README.md).
JARSIGNER_AAB_CI = _fixture("jarsigner-verify-strict-aab-ci.txt")
KEYTOOL_EXPIRED = _fixture("keytool-printcert-jarfile-expired.txt")

AAB_SHA256 = "932d7cb1330dc712178067bb850475bf34b07002276e692b51db74136b713b2b"
AAB_DN = "CN=Simple Stretch Test Release, O=Fixture, L=Somewhere, C=US"
AAB_SHA256_KEYTOOL = ":".join(AAB_SHA256[i:i + 2] for i in range(0, len(AAB_SHA256), 2)).upper()
AAB_DEBUG_SHA256 = "6193e75c5bb46e073d0cc2df81b312c6fc40c2215a5b24dd9d52b0d32338cb02"
AAB_OTHER_SHA256 = "62f1743dd8c84447a64a86a40149ea0d66d87c57cc499994827643be9d0128e0"
AAB_OTHER_DN = "CN=Someone Else, O=Fixture, C=US"

# The validity window of the signed capture's certificate ("Valid from: Sun Oct 25 10:46:58 UTC
# 2026 until: Thu Mar 12 10:46:58 UTC 2054") and of the expired capture's (one day, ended
# Fri Oct 23 10:56:28 UTC 2026). The clock is fixed in every test so the tests do not rot.
AAB_VALID = (datetime(2026, 10, 25, 10, 46, 58, tzinfo=timezone.utc),
             datetime(2054, 3, 12, 10, 46, 58, tzinfo=timezone.utc))
EXPIRED_VALID = (datetime(2026, 10, 22, 10, 56, 28, tzinfo=timezone.utc),
                 datetime(2026, 10, 23, 10, 56, 28, tzinfo=timezone.utc))
NOW = datetime(2026, 11, 1, 12, 0, 0, tzinfo=timezone.utc)

# jarsigner -strict exit codes as captured: 4 for every signed fixture (the signer certificate is
# self-signed and chains to no CA, as every Android signing key does), 16 for the unsigned jar.
JARSIGNER_SELF_SIGNED_EXIT = 4
JARSIGNER_UNSIGNED_EXIT = 16


class ParseKeytoolJarfileCertsTests(unittest.TestCase):

    def test_reads_the_real_signed_capture(self):
        signers = gate.parse_keytool_jarfile_certs(KEYTOOL_SIGNED)
        self.assertEqual(
            signers, [gate.SignerFacts("Signer #1", AAB_DN, AAB_SHA256, AAB_VALID)])

    def test_reads_the_real_debug_signed_capture(self):
        signers = gate.parse_keytool_jarfile_certs(KEYTOOL_DEBUG)
        self.assertEqual([s.sha256 for s in signers], [AAB_DEBUG_SHA256])
        self.assertEqual(signers[0].dn, "CN=Android Debug, O=Android, C=US")

    def test_reads_every_signer_of_the_real_two_signer_capture(self):
        signers = gate.parse_keytool_jarfile_certs(KEYTOOL_TWO_SIGNERS)
        self.assertEqual(
            [(s.label, s.dn, s.sha256) for s in signers],
            [("Signer #1", AAB_OTHER_DN, AAB_OTHER_SHA256), ("Signer #2", AAB_DN, AAB_SHA256)])

    def test_the_real_unsigned_capture_has_no_signers(self):
        self.assertEqual(gate.parse_keytool_jarfile_certs(KEYTOOL_UNSIGNED), [])

    def test_empty_output_is_unparseable(self):
        # keytool says "Not a signed jar file" for an unsigned jar; silence is not that.
        with self.assertRaises(gate.MalformedKeytoolOutput):
            gate.parse_keytool_jarfile_certs("")

    def test_only_the_first_certificate_of_a_chain_is_the_signer(self):
        # A chained signer prints its own certificate first, then its issuers.
        chained = KEYTOOL_SIGNED.rstrip("\n") + "\n\n" + KEYTOOL_TWO_SIGNERS.split(
            "Signer #2:")[0].split("Signer #1:")[1].replace("Certificate #1:", "Certificate #2:")
        signers = gate.parse_keytool_jarfile_certs(chained)
        self.assertEqual(
            signers, [gate.SignerFacts("Signer #1", AAB_DN, AAB_SHA256, AAB_VALID)])

    def test_an_unrecognized_line_is_unparseable_not_skipped(self):
        with self.assertRaises(gate.MalformedKeytoolOutput):
            gate.parse_keytool_jarfile_certs(
                KEYTOOL_SIGNED.replace("Version: 3", "Version: 3\nSigner moved: elsewhere"))

    def test_a_signer_without_a_sha256_fingerprint_is_unparseable(self):
        text = "\n".join(line for line in KEYTOOL_SIGNED.splitlines() if "SHA256:" not in line)
        with self.assertRaises(gate.MalformedKeytoolOutput):
            gate.parse_keytool_jarfile_certs(text)

    def test_a_signer_without_an_owner_is_unparseable(self):
        text = "\n".join(line for line in KEYTOOL_SIGNED.splitlines() if "Owner:" not in line)
        with self.assertRaises(gate.MalformedKeytoolOutput):
            gate.parse_keytool_jarfile_certs(text)

    def test_a_certificate_outside_any_signer_is_unparseable(self):
        with self.assertRaises(gate.MalformedKeytoolOutput):
            gate.parse_keytool_jarfile_certs(KEYTOOL_SIGNED.split("Signer #1:\n", 1)[1])

    def test_unparseable_errors_carry_the_raw_output(self):
        with self.assertRaises(gate.MalformedKeytoolOutput) as caught:
            gate.parse_keytool_jarfile_certs("something keytool never printed\n")
        self.assertIn("something keytool never printed", str(caught.exception))


class AssessAabTests(unittest.TestCase):
    """The same verdict as for an APK, fed by the keytool parser."""

    def _assess(self, text, pin, now=NOW):
        return gate.assess(gate.parse_keytool_jarfile_certs(text), pin, now=now)

    def test_the_correctly_signed_aab_passes_with_and_without_a_pin(self):
        for pin in (AAB_SHA256, AAB_SHA256_KEYTOOL, None):
            with self.subTest(pin=pin):
                verdict = self._assess(KEYTOOL_SIGNED, pin)
                self.assertTrue(verdict.ok, verdict.reasons)

    def test_the_unsigned_aab_fails(self):
        for pin in (AAB_SHA256, None):
            with self.subTest(pin=pin):
                verdict = self._assess(KEYTOOL_UNSIGNED, pin)
                self.assertFalse(verdict.ok)
                self.assertIn("unsigned", " ".join(verdict.reasons))

    def test_the_debug_signed_aab_fails_and_is_named(self):
        for pin in (AAB_SHA256, None):
            with self.subTest(pin=pin):
                verdict = self._assess(KEYTOOL_DEBUG, pin)
                self.assertFalse(verdict.ok)
                self.assertIn("fell back", " ".join(verdict.reasons))

    def test_the_two_signer_aab_fails_even_beside_the_release_key(self):
        for pin in (AAB_SHA256, None):
            with self.subTest(pin=pin):
                verdict = self._assess(KEYTOOL_TWO_SIGNERS, pin)
                self.assertFalse(verdict.ok)
                self.assertIn("2 signing certificates", " ".join(verdict.reasons))

    def test_a_wrong_pin_fails_naming_both(self):
        verdict = self._assess(KEYTOOL_SIGNED, OTHER_SHA256)
        self.assertFalse(verdict.ok)
        self.assertIn(AAB_SHA256, " ".join(verdict.reasons))
        self.assertIn(OTHER_SHA256, " ".join(verdict.reasons))


    def test_a_certificate_outside_its_validity_window_fails(self):
        # Backstop for jarsigner: keytool's own "Valid from: ... until: ..." of the signer.
        for text, now in ((KEYTOOL_EXPIRED, NOW),
                          (KEYTOOL_SIGNED, datetime(2026, 10, 25, 10, 46, 57, tzinfo=timezone.utc)),
                          (KEYTOOL_SIGNED, datetime(2054, 3, 12, 10, 46, 59, tzinfo=timezone.utc))):
            with self.subTest(now=now), self.subTest(text=text[:200]):
                verdict = self._assess(text, None, now=now)
                self.assertFalse(verdict.ok)
                self.assertIn("validity", " ".join(verdict.reasons))

    def test_a_certificate_inside_its_validity_window_passes(self):
        for now in AAB_VALID + (NOW,):
            with self.subTest(now=now):
                self.assertTrue(self._assess(KEYTOOL_SIGNED, AAB_SHA256, now=now).ok)


class KeytoolValidityTests(unittest.TestCase):
    """The signer certificate's validity window, read from keytool's `Valid from:` line."""

    def test_reads_the_window_of_the_real_captures(self):
        self.assertEqual(gate.parse_keytool_jarfile_certs(KEYTOOL_SIGNED)[0].valid, AAB_VALID)
        self.assertEqual(
            gate.parse_keytool_jarfile_certs(KEYTOOL_EXPIRED)[0].valid, EXPIRED_VALID)

    def test_the_timezone_token_is_ignored_and_read_as_utc(self):
        text = KEYTOOL_SIGNED.replace(" UTC ", " GMT ")
        self.assertEqual(gate.parse_keytool_jarfile_certs(text)[0].valid, AAB_VALID)

    def test_an_unparseable_validity_line_is_unparseable_not_skipped(self):
        for bad in ("Valid from: 25/10/2026 until: 12/03/2054",
                    # A German-locale JDK:
                    "Valid from: So. Okt. 25 10:46:58 UTC 2026 "
                    "until: Do. M\u00e4rz 12 10:46:58 UTC 2054",
                    "Valid from: Sun Oct 25 10:46:58 UTC 2026"):
            with self.subTest(bad=bad), self.assertRaises(gate.MalformedKeytoolOutput):
                gate.parse_keytool_jarfile_certs(KEYTOOL_SIGNED.replace(
                    "Valid from: Sun Oct 25 10:46:58 UTC 2026 until: Thu Mar 12 10:46:58 UTC 2054",
                    bad))

    def test_a_signer_without_a_validity_line_is_unparseable(self):
        text = "\n".join(line for line in KEYTOOL_SIGNED.splitlines() if "Valid from:" not in line)
        with self.assertRaises(gate.MalformedKeytoolOutput):
            gate.parse_keytool_jarfile_certs(text)


class JarToolInvocationTests(unittest.TestCase):

    def _completed(self, returncode, stdout, stderr=""):
        return subprocess.CompletedProcess([], returncode, stdout=stdout, stderr=stderr)

    def test_jarsigner_is_run_with_verify_strict(self):
        with mock.patch.object(gate.subprocess, "run", return_value=self._completed(
                JARSIGNER_SELF_SIGNED_EXIT, JARSIGNER_SIGNED)) as run:
            gate.verify_jar("app.aab", jarsigner="/jdk/bin/jarsigner")
        self.assertEqual(
            run.call_args[0][0], ["/jdk/bin/jarsigner", "-verify", "-strict", "app.aab"])

    def test_a_self_signed_release_key_passes_jarsigner(self):
        # Captured: every signed fixture exits 4 under -strict, only for the self-signed key.
        for code in (0, JARSIGNER_SELF_SIGNED_EXIT):
            with self.subTest(code=code), mock.patch.object(
                    gate.subprocess, "run", return_value=self._completed(code, JARSIGNER_SIGNED)):
                gate.verify_jar("app.aab", jarsigner="/jdk/bin/jarsigner")

    def test_the_unsigned_capture_fails_jarsigner(self):
        with mock.patch.object(gate.subprocess, "run", return_value=self._completed(
                JARSIGNER_UNSIGNED_EXIT, JARSIGNER_UNSIGNED)):
            with self.assertRaises(gate.JarVerificationFailed) as caught:
                gate.verify_jar("app.aab", jarsigner="/jdk/bin/jarsigner")
        self.assertIn("jar is unsigned", str(caught.exception))

    def test_jar_is_unsigned_fails_whatever_the_exit_code(self):
        for code in (0, JARSIGNER_SELF_SIGNED_EXIT):
            with self.subTest(code=code), mock.patch.object(
                    gate.subprocess, "run", return_value=self._completed(code, JARSIGNER_UNSIGNED)):
                with self.assertRaises(gate.JarVerificationFailed):
                    gate.verify_jar("app.aab", jarsigner="/jdk/bin/jarsigner")

    def test_any_other_strict_exit_bit_fails(self):
        # 1: a broken signature (e.g. a digest error); 16: unsigned entries; 8, 32, 64: others.
        for code in (1, 8, 16, 20, 32, 64):
            with self.subTest(code=code), mock.patch.object(
                    gate.subprocess, "run", return_value=self._completed(code, JARSIGNER_SIGNED)):
                with self.assertRaises(gate.JarVerificationFailed):
                    gate.verify_jar("app.aab", jarsigner="/jdk/bin/jarsigner")

    def test_output_without_jar_verified_fails(self):
        with mock.patch.object(gate.subprocess, "run", return_value=self._completed(0, "")):
            with self.assertRaises(gate.JarVerificationFailed):
                gate.verify_jar("app.aab", jarsigner="/jdk/bin/jarsigner")

    def _verify(self, code, stdout):
        with mock.patch.object(gate.subprocess, "run", return_value=self._completed(code, stdout)):
            gate.verify_jar("app.aab", jarsigner="/jdk/bin/jarsigner")

    def test_the_signed_capture_passes_with_exit_4(self):
        self._verify(JARSIGNER_SELF_SIGNED_EXIT, JARSIGNER_SIGNED)

    def test_an_expired_signer_certificate_fails_although_it_is_exit_4(self):
        # Captured: an expired certificate sets the same -strict bit 4 as a self-signed one.
        with self.assertRaises(gate.JarVerificationFailed) as caught:
            self._verify(JARSIGNER_SELF_SIGNED_EXIT, JARSIGNER_EXPIRED)
        self.assertIn("expired", str(caught.exception))

    def test_a_not_yet_valid_signer_certificate_fails_although_it_is_exit_4(self):
        with self.assertRaises(gate.JarVerificationFailed) as caught:
            self._verify(JARSIGNER_SELF_SIGNED_EXIT, JARSIGNER_NOT_YET_VALID)
        self.assertIn("not yet valid", str(caught.exception))

    def test_an_unrecognized_warning_line_fails_closed(self):
        text = JARSIGNER_SIGNED.replace(
            "This jar contains signatures that do not include a timestamp.",
            "This jar contains entries whose signer certificate's KeyUsage extension doesn't "
            "allow code signing.\nThis jar contains signatures that do not include a timestamp.")
        self.assertNotEqual(text, JARSIGNER_SIGNED)
        with self.assertRaises(gate.JarVerificationFailed) as caught:
            self._verify(JARSIGNER_SELF_SIGNED_EXIT, text)
        self.assertIn("KeyUsage", str(caught.exception))

    def test_a_chain_invalid_for_another_reason_fails(self):
        text = JARSIGNER_SIGNED.replace(
            "unable to find valid certification path to requested target",
            "validity check failed")
        self.assertNotEqual(text, JARSIGNER_SIGNED)
        with self.assertRaises(gate.JarVerificationFailed):
            self._verify(JARSIGNER_SELF_SIGNED_EXIT, text)

    def test_exit_4_without_the_self_signed_line_fails(self):
        text = JARSIGNER_SIGNED.replace(
            "This jar contains entries whose signer certificate is self-signed.\n", "")
        self.assertNotEqual(text, JARSIGNER_SIGNED)
        with self.assertRaises(gate.JarVerificationFailed) as caught:
            self._verify(JARSIGNER_SELF_SIGNED_EXIT, text)
        self.assertIn("self-signed", str(caught.exception))

    # The real AAB from CI: a POSIX-attributes warning and a JarFile/JarInputStream
    # inconsistencies section, because bundletool writes META-INF/MANIFEST.MF after the entries.

    _ENTRY_LINE = ("- Entry BUNDLE-METADATA/com.android.tools/d8.json is signed in JarFile but is "
                   "not signed in JarInputStream")

    def test_the_real_ci_aab_capture_passes_with_exit_4(self):
        self._verify(JARSIGNER_SELF_SIGNED_EXIT, JARSIGNER_AAB_CI)

    def test_the_reverse_inconsistency_fails_closed(self):
        # Unsigned in JarFile (what verification reads) is the dangerous direction.
        for replacement in (
                "- Entry BUNDLE-METADATA/com.android.tools/d8.json is not signed in JarFile but "
                "is signed in JarInputStream",
                "- Entry BUNDLE-METADATA/com.android.tools/d8.json is missing when reading via "
                "JarFile",
                "- Manifest is missing when reading via JarFile"):
            text = JARSIGNER_AAB_CI.replace(self._ENTRY_LINE, replacement)
            with self.subTest(replacement=replacement):
                self.assertNotEqual(text, JARSIGNER_AAB_CI)
                with self.assertRaises(gate.JarVerificationFailed) as caught:
                    self._verify(JARSIGNER_SELF_SIGNED_EXIT, text)
                self.assertIn("unrecognized warning", str(caught.exception))

    def test_an_unrecognized_line_under_the_inconsistencies_header_fails_closed(self):
        text = JARSIGNER_AAB_CI.replace(
            "- Manifest is missing when reading via JarInputStream\n",
            "Something else entirely\n- Manifest is missing when reading via JarInputStream\n")
        self.assertNotEqual(text, JARSIGNER_AAB_CI)
        with self.assertRaises(gate.JarVerificationFailed) as caught:
            self._verify(JARSIGNER_SELF_SIGNED_EXIT, text)
        self.assertIn("Something else entirely", str(caught.exception))

    def test_entry_lines_outside_the_inconsistencies_section_fail_closed(self):
        # The section ends at its blank line; an entry line is accepted only inside it.
        header = ("This JAR file contains internal inconsistencies that may result in different "
                  "contents when reading via JarFile and JarInputStream:\n")
        text = JARSIGNER_AAB_CI.replace(header, "")
        self.assertNotEqual(text, JARSIGNER_AAB_CI)
        with self.assertRaises(gate.JarVerificationFailed):
            self._verify(JARSIGNER_SELF_SIGNED_EXIT, text)
        text = JARSIGNER_SIGNED.replace(
            "Re-run with", self._ENTRY_LINE + "\n\nRe-run with")
        self.assertNotEqual(text, JARSIGNER_SIGNED)
        with self.assertRaises(gate.JarVerificationFailed):
            self._verify(JARSIGNER_SELF_SIGNED_EXIT, text)

    def test_a_line_after_the_inconsistencies_section_is_checked_again(self):
        text = JARSIGNER_AAB_CI.replace(
            "\nRe-run with", "\nThis jar contains unsigned entries which have not been "
            "integrity-checked.\n\nRe-run with")
        self.assertNotEqual(text, JARSIGNER_AAB_CI)
        with self.assertRaises(gate.JarVerificationFailed) as caught:
            self._verify(JARSIGNER_SELF_SIGNED_EXIT, text)
        self.assertIn("unsigned entries", str(caught.exception))

    def test_the_ci_capture_with_an_expired_certificate_still_fails(self):
        expired = [line for line in JARSIGNER_EXPIRED.splitlines() if "expired" in line]
        self.assertTrue(expired)
        text = JARSIGNER_AAB_CI.replace(
            "Warning: \n", "Warning: \n" + "\n".join(expired) + "\n")
        self.assertNotEqual(text, JARSIGNER_AAB_CI)
        with self.assertRaises(gate.JarVerificationFailed) as caught:
            self._verify(JARSIGNER_SELF_SIGNED_EXIT, text)
        self.assertIn("expired", str(caught.exception))

    def test_keytool_is_run_with_printcert_jarfile_and_returns_stdout(self):
        with mock.patch.object(gate.subprocess, "run", return_value=self._completed(
                0, KEYTOOL_SIGNED)) as run:
            result = gate.print_jar_certs("app.aab", keytool="/jdk/bin/keytool")
        self.assertEqual(
            run.call_args[0][0], ["/jdk/bin/keytool", "-printcert", "-jarfile", "app.aab"])
        self.assertEqual(result, KEYTOOL_SIGNED)

    def test_a_keytool_failure_is_a_failure(self):
        with mock.patch.object(gate.subprocess, "run", return_value=self._completed(
                1, "", "keytool error: java.lang.SecurityException: SHA-384 digest error")):
            with self.assertRaises(gate.MalformedKeytoolOutput) as caught:
                gate.print_jar_certs("app.aab", keytool="/jdk/bin/keytool")
        self.assertIn("digest error", str(caught.exception))


class FindJdkToolTests(unittest.TestCase):

    def test_prefers_the_tool_on_path(self):
        with mock.patch.object(gate.shutil, "which", return_value="/usr/bin/keytool"):
            self.assertEqual(gate.find_jdk_tool("keytool"), "/usr/bin/keytool")

    def test_falls_back_to_java_home_bin(self):
        expected = os.path.join("/jdk", "bin", "jarsigner")
        with mock.patch.object(gate.shutil, "which", return_value=None), \
                mock.patch.dict(os.environ, {"JAVA_HOME": "/jdk"}, clear=False), \
                mock.patch.object(gate.os.path, "isfile", side_effect=lambda p: p == expected), \
                mock.patch.object(gate.os, "access", return_value=True):
            self.assertEqual(gate.find_jdk_tool("jarsigner"), expected)

    def test_not_found_is_an_error(self):
        env = {k: v for k, v in os.environ.items() if k != "JAVA_HOME"}
        with mock.patch.object(gate.shutil, "which", return_value=None), \
                mock.patch.dict(os.environ, env, clear=True):
            with self.assertRaises(OSError):
                gate.find_jdk_tool("keytool")


class MainAabTests(unittest.TestCase):
    """main() dispatches on the extension: .aab to the JDK jar tools, .apk to apksigner."""

    def _main(self, argv, keytool_out=KEYTOOL_SIGNED, jarsigner_out=JARSIGNER_SIGNED,
              jarsigner_exit=JARSIGNER_SELF_SIGNED_EXIT, env_pin=AAB_SHA256):
        calls = []

        def run(cmd, **_kwargs):
            calls.append(cmd)
            tool = os.path.basename(cmd[0])
            if tool == "jarsigner":
                return subprocess.CompletedProcess(cmd, jarsigner_exit, jarsigner_out, "")
            if tool == "keytool":
                return subprocess.CompletedProcess(cmd, 0, keytool_out, "")
            if tool == "apksigner":
                return subprocess.CompletedProcess(cmd, 0, NON_VERBOSE_OUTPUT, "")
            raise AssertionError("unexpected tool {0}".format(cmd))

        env = dict(os.environ)
        env.pop(gate.EXPECTED_ENV, None)
        if env_pin is not None:
            env[gate.EXPECTED_ENV] = env_pin
        out = StringIO()
        with mock.patch.dict(os.environ, env, clear=True), \
                mock.patch.object(gate.shutil, "which", side_effect=lambda n: "/tools/" + n), \
                mock.patch.object(gate.subprocess, "run", side_effect=run), \
                mock.patch.object(gate, "_utcnow", return_value=NOW), \
                redirect_stdout(out):
            code = gate.main(argv)
        return code, out.getvalue(), calls

    def test_a_correctly_signed_aab_runs_both_jar_tools_and_passes(self):
        code, out, calls = self._main(["simple-vocabulary-1.0.0-release.aab"])
        self.assertEqual(code, 0, out)
        self.assertEqual([os.path.basename(c[0]) for c in calls], ["jarsigner", "keytool"])
        self.assertIn(AAB_SHA256, out)

    def test_the_pin_may_be_in_keytool_form_or_absent(self):
        for pin in (AAB_SHA256_KEYTOOL, None):
            with self.subTest(pin=pin):
                code, out, _ = self._main(["app.aab"], env_pin=pin)
                self.assertEqual(code, 0, out)

    def test_an_unsigned_aab_fails(self):
        code, out, _ = self._main(
            ["app.aab"], keytool_out=KEYTOOL_UNSIGNED, jarsigner_out=JARSIGNER_UNSIGNED,
            jarsigner_exit=JARSIGNER_UNSIGNED_EXIT)
        self.assertEqual(code, 1)
        self.assertIn("::error title=Release signature::app.aab", out)

    def test_a_debug_signed_aab_fails(self):
        code, out, _ = self._main(["app.aab"], keytool_out=KEYTOOL_DEBUG)
        self.assertEqual(code, 1)
        self.assertIn("Android Debug", out)

    def test_a_two_signer_aab_fails(self):
        code, _, _ = self._main(["app.aab"], keytool_out=KEYTOOL_TWO_SIGNERS)
        self.assertEqual(code, 1)

    def test_a_wrong_pin_fails(self):
        code, _, _ = self._main(["app.aab"], env_pin=OTHER_SHA256)
        self.assertEqual(code, 1)

    def test_a_broken_jar_signature_fails_before_keytool_is_trusted(self):
        code, _, calls = self._main(["app.aab"], jarsigner_exit=1)
        self.assertEqual(code, 1)
        self.assertNotIn("keytool", [os.path.basename(c[0]) for c in calls])

    def test_an_expired_aab_fails_at_jarsigner(self):
        code, out, calls = self._main(
            ["app.aab"], keytool_out=KEYTOOL_EXPIRED, jarsigner_out=JARSIGNER_EXPIRED)
        self.assertEqual(code, 1)
        self.assertIn("expired", out)
        self.assertNotIn("keytool", [os.path.basename(c[0]) for c in calls])

    def test_an_expired_certificate_fails_even_if_jarsigner_passed(self):
        # The keytool backstop: jarsigner's verdict alone is not trusted for validity.
        code, out, _ = self._main(["app.aab"], keytool_out=KEYTOOL_EXPIRED)
        self.assertEqual(code, 1)
        self.assertIn("validity", out)

    def test_apks_and_aabs_are_dispatched_to_their_own_tools(self):
        code, out, calls = self._main(
            ["app.apk", "app.aab"], env_pin=None)
        self.assertEqual(code, 0, out)
        self.assertEqual(
            [os.path.basename(c[0]) for c in calls], ["apksigner", "jarsigner", "keytool"])


class StandardLibraryOnlyTests(unittest.TestCase):
    """The gate runs on the runner's bare python3, with nothing installed."""

    def test_the_gate_imports_only_the_standard_library(self):
        allowed = {"argparse", "glob", "os", "re", "shutil", "subprocess", "sys", "collections",
                   "datetime"}
        with open(gate.__file__, encoding="utf-8") as handle:
            imported = set()
            for line in handle:
                stripped = line.strip()
                if stripped.startswith("import "):
                    imported.add(stripped.split()[1].split(".")[0])
                elif stripped.startswith("from ") and " import " in stripped:
                    imported.add(stripped.split()[1].split(".")[0])
        self.assertLessEqual(imported, allowed)


if __name__ == "__main__":
    unittest.main()
