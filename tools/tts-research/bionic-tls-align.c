// Test-only static Bionic executable, not app shared library.
__thread __attribute__((aligned(64),used)) volatile int rv_static_bionic_tls_alignment = 1;
