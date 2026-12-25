import pathlib
import struct
import tempfile
import unittest
import zipfile
from check_native_alignment import audit, load_segments, PAGE


def elf64(align=PAGE, address=0, machine=183):
    # Minimal little-endian ELF64 program header with one PT_LOAD.
    header = bytearray(64)
    header[:7] = b"\x7fELF\x02\x01\x01"
    struct.pack_into("<H", header, 18, machine)
    struct.pack_into("<Q", header, 32, 64)
    struct.pack_into("<HH", header, 54, 56, 1)
    segment = struct.pack("<IIQQQQQQ", 1, 5, 0, address, 0, 120, 120, align)
    return bytes(header) + segment


class NativeAlignmentTest(unittest.TestCase):
    def audit_artifact(self, suffix, data, compression, abi="arm64-v8a"):
        with tempfile.TemporaryDirectory() as tmp:
            artifact = pathlib.Path(tmp) / ("test" + suffix)
            prefix = "jni" if suffix == ".aar" else "lib"
            with zipfile.ZipFile(artifact, "w", compression=compression) as archive:
                archive.writestr(f"{prefix}/{abi}/libtest.so", data)
            return audit(artifact, lambda _: None)

    def test_correct_64bit_elf(self):
        self.assertEqual(load_segments(elf64()), (2, 183, [(PAGE, 0)]))

    def test_compressed_apk_still_rejects_4k_elf(self):
        self.assertEqual(self.audit_artifact(".apk", elf64(4096), zipfile.ZIP_DEFLATED), (1, 1, 1))

    def test_elf_requires_congruent_virtual_address(self):
        self.assertEqual(self.audit_artifact(".aar", elf64(PAGE, 4096), zipfile.ZIP_STORED), (1, 1, 1))

    def test_unaligned_stored_apk_rejected_even_with_good_elf(self):
        self.assertEqual(self.audit_artifact(".apk", elf64(), zipfile.ZIP_STORED), (1, 1, 1))

    def test_compressed_good_elf_passes(self):
        self.assertEqual(self.audit_artifact(".apk", elf64(), zipfile.ZIP_DEFLATED), (1, 1, 0))

    def test_aar_zip_offsets_ignored_for_good_elf(self):
        self.assertEqual(self.audit_artifact(".aar", elf64(), zipfile.ZIP_STORED), (1, 1, 0))

    def test_truncated_elf_is_rejected(self):
        self.assertEqual(self.audit_artifact(".aar", b"bad", zipfile.ZIP_STORED), (1, 1, 1))

    def test_wrong_abi_machine_is_rejected(self):
        self.assertEqual(self.audit_artifact(".aar", elf64(machine=62), zipfile.ZIP_STORED), (1, 1, 1))

    def test_32_bit_4k_does_not_fail_64_bit_policy(self):
        self.assertEqual(self.audit_artifact(".aar", elf64(4096), zipfile.ZIP_STORED, "armeabi-v7a"), (1, 0, 0))

if __name__ == "__main__":
    unittest.main()
