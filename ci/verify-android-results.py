from pathlib import Path
import hashlib,json,re,sys,xml.etree.ElementTree as ET,zipfile

evidence,reports,out=map(Path,sys.argv[1:]);cases=set();failures=[];skips=[]
for file in evidence.rglob('TEST-*.xml'):
 for case in ET.parse(file).getroot().iter('testcase'):
  identity=case.get('classname')+'#'+case.get('name');cases.add(identity)
  if case.find('failure') is not None or case.find('error') is not None:failures.append(identity)
  if case.find('skipped') is not None:skips.append(identity)
pages=[p for p in reports.rglob('index.html') if p.as_posix().endswith('/tests/testDebugUnitTest/index.html')]
assert len(pages)==1,('Missing unit report',len(pages))
page=pages[0].read_text(encoding='utf-8')
units={key:int(re.search(r'id="'+key+r'"[^>]*>\s*<div class="counter">(\d+)</div>',page).group(1)) for key in ['tests','failures','ignored']}
archives=[p for p in evidence.rglob('*.zip') if p.name=='workflow-pc-order.zip']
assert len(archives)==1,'One original Android export is required'
with zipfile.ZipFile(archives[0]) as archive:
 assert archive.testzip() is None,'Damaged Android export'
 manifest=json.loads(archive.read('manifest.json'));files=manifest['files']
 assert manifest['schema']==1 and files
 for file in files:
  data=archive.read(file['path']);assert len(data)==file['bytes'] and hashlib.sha256(data).hexdigest()==file['sha256'],'Changed original export file'
report={'androidTests':len(cases),'androidFailures':failures,'androidSkipped':skips,'unitTests':units,'passed':len(cases)==130 and not failures and not skips and units=={'tests':102,'failures':0,'ignored':0},'originalExportFilesVerified':len(files),'cases':sorted(cases)}
out.write_text(json.dumps(report,indent=2)+'\n',encoding='utf-8')
assert report['passed'],report
print('130 Android and 102 unit checks passed; no failures or skipped tests; original Android export retained')
