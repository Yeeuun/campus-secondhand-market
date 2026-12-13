"""Package source, contracts, current binaries and the authoritative requirements."""
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED

root = Path(__file__).resolve().parents[1]
output = root / 'deliverables' / 'CampusMarket-D-Sprint1.zip'
output.parent.mkdir(exist_ok=True)
files = [root / name for name in ('.gitignore', 'README.md', 'PRODUCT.md')]
for folder in ('backend/src', 'docs', 'database', 'scripts'):
    files.extend(p for p in (root / folder).rglob('*') if p.is_file() and '__pycache__' not in p.parts)
files.append(root / 'backend/pom.xml')
for pattern in ('*.json', '*.js', '*.html'):
    files.extend((root / 'frontend').glob(pattern))
for folder in ('frontend/src', 'frontend/e2e'):
    files.extend(p for p in (root / folder).rglob('*') if p.is_file())
files.extend((root / 'backend/target').glob('*.jar'))
files.extend(root / name for name in (
    'Campus_Secondhand_Sprint1_SRS_V1.0_Baseline (1).docx',
    '一期系统设计说明书.docx', '一期软件设计说明书.docx',
))
with ZipFile(output, 'w', ZIP_DEFLATED) as archive:
    for path in sorted(set(files)):
        archive.write(path, path.relative_to(root).as_posix())
with ZipFile(output) as archive:
    assert archive.testzip() is None
    assert not any('/node_modules/' in name or name.startswith(('.tools/', '.runtime/')) for name in archive.namelist())
    print(f'{output}\n{len(archive.namelist())} files; {output.stat().st_size} bytes; ZIP verified')
