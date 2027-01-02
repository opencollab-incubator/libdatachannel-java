from conan import ConanFile


class LibDataChannel(ConanFile):
    settings = "os", "arch", "compiler", "build_type"
    requires = "openssl/3.6.3"
    generators = "CMakeDeps"

    default_options = {"openssl/*:shared": False}
