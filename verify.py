"""Optional package audit. python verify.py <build workspace>"""
import hashlib
from pathlib import Path
import struct
import sys
import zipfile

work = Path(sys.argv[1])
apk = Path(__file__).with_name("Lupa-Sico.apk")
with zipfile.ZipFile(apk) as z:
    assert not any("\\" in i.orig_filename for i in z.infolist()), "Invalid Android asset paths"
    assert z.testzip() is None
    for folder in ("assets", "lib"):
        for f in (work / folder).rglob("*"):
            if f.is_file():
                assert z.read(f.relative_to(work).as_posix()) == f.read_bytes(), f
    assert len(z.namelist()) == len(set(z.namelist()))
    assert "assets/system.txt" in z.namelist()
    assert not any(n.endswith(".gguf") for n in z.namelist())

exports, imports, needed = set(), set(), set()
directory = work / "lib/arm64-v8a"
libs = {p.name for p in directory.glob("*.so")}
for f in directory.glob("*.so"):
    data = f.read_bytes()
    assert data[:4] == b"\x7fELF"
    if f.name.startswith("libggml-htp-"):
        assert struct.unpack_from("<H", data, 18)[0] == 164, f
        continue
    assert data[4] == 2 and struct.unpack_from("<H", data, 18)[0] == 183, f
    for i in range(struct.unpack_from("<H", data, 56)[0]):
        segment = struct.unpack_from("<IIQQQQQQ", data, 64 + 56*i)
        if segment[0] == 1:
            assert segment[-1] >= 16384, f
    sections = [struct.unpack_from("<IIQQQQIIQQ", data, struct.unpack_from("<Q",data,40)[0]+i*64)
                for i in range(struct.unpack_from("<H",data,60)[0])]
    for _,kind,_,_,offset,n,link,*_ in sections:
        if kind not in (6,11):
            continue
        def string(i):
            pos = sections[link][4]+i
            return data[pos:data.index(b"\0",pos)].decode()
        if kind == 6:
            needed.update(string(x) for k,x in struct.iter_unpack("<QQ",data[offset:offset+n]) if k==1)
        elif f.name != "libcpuonly.so":
            for name,info,_,index,*_ in struct.iter_unpack("<IBBHQQ",data[offset:offset+n]):
                if not name:
                    continue
                s = string(name)
                if index:
                    exports.add(s)
                elif s.startswith(("ggml_", "llama_", "mtmd_")):
                    imports.add(s)
assert not imports-exports, imports-exports
platform = {"libc.so","libm.so","libdl.so","liblog.so","libjnigraphics.so","libz.so","libOpenCL.so","libandroid.so"}
assert not needed-libs-platform, needed-libs-platform
assert {"lupa_load","lupa_step","ggml_backend_hexagon_reg"} <= exports
print(len(libs), "libraries,",len(imports),"native API references checked")
print("SHA256",hashlib.sha256(apk.read_bytes()).hexdigest())
