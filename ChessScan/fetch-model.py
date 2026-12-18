"""Recreate the bundled NNUE asset from the official Stockfish 19 release."""
import hashlib, pathlib, sys, tarfile, urllib.request, tempfile, zipfile

url='https://github.com/official-stockfish/Stockfish/releases/download/sf_19/stockfish-android-arm64-universal.tar.gz'
expected='1a298aa575a085434d29027978dc36867fe9c5bcea9376654b7a8eba1e52dfc2'
with tempfile.TemporaryDirectory() as d:
    archive=sys.argv[1] if len(sys.argv)>1 else urllib.request.urlretrieve(url,d+'/sf.tar.gz')[0]
    if zipfile.is_zipfile(archive):
        with zipfile.ZipFile(archive) as z:
            path='assets/nn-1a298aa575a0.nnue'
            network=z.read(path if path in z.namelist() else 'base/'+path)
    else:
        with tarfile.open(archive) as f:
            data=f.extractfile('stockfish/stockfish-android-arm64-universal').read()
        offset=data.index(bytes.fromhex('fa8a446a'))
        network=data[offset:offset+98511183]
    if hashlib.sha256(network).hexdigest()!=expected:
        raise ValueError('Unexpected Stockfish network. Check the release.')
    dest=pathlib.Path(__file__).resolve().parent / 'app/src/main/assets/nn-1a298aa575a0.nnue'
    dest.write_bytes(network)
    print('Verified',dest.name)
