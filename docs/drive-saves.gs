// Keeps the saves of Portal Launcher in the folder "saves" of your shared ROMs folder.
// It runs in your own Google account and touches nothing outside that one folder.
// Put in your folder's id and a long secret word of your own, then: Deploy > New deployment > Web app,
// Execute as: Me, Who has access: Anyone. Put the address it gives, with ?k=<the secret>, on the second line of ROMs/drive.txt.
const ROMS = 'FOLDER_ID';
const SECRET = 'SECRET_WORD';

function doGet(e) { return answer(e, p => p.do === 'list' ? list() : p.do === 'get' ? get(p.id) : fail('what?')); }
function doPost(e) { return answer(e, p => p.do === 'put' ? put(p.path, p.sum, e.postData.contents) : fail('what?')); }

function fail(why) { throw new Error(why); }
function answer(e, work) {
  let s;
  try { s = e.parameter.k === SECRET ? 'ok\n' + work(e.parameter) : 'no\nwrong secret'; } catch (x) { s = 'no\n' + x.message; }
  return ContentService.createTextOutput(s).setMimeType(ContentService.MimeType.TEXT);
}
function saves() {
  const roms = DriveApp.getFolderById(ROMS), there = roms.getFoldersByName('saves');
  return there.hasNext() ? there.next() : roms.createFolder('saves');
}
// A save's name is its path with ~ for /, its description is the sum of what is in it.
function list() {
  const out = [], files = saves().getFiles();
  while (files.hasNext()) {
    const f = files.next(), sum = f.getDescription();
    if (/^[0-9a-f]{32}$/.test(sum || '')) out.push([f.getName().replace(/~/g, '/'), f.getId(), sum, f.getLastUpdated().getTime()].join('\t'));
  }
  return out.join('\n');
}
function get(id) {
  const f = DriveApp.getFileById(id), up = f.getParents();
  if (!up.hasNext() || up.next().getId() !== saves().getId()) fail('not a save');
  return Utilities.base64Encode(f.getBlob().getBytes());
}
function put(path, sum, body) {
  if (!/^(RetroArch|3DS|PSP)\/[^\t\n~]+$/.test(path) || !/^[0-9a-f]{32}$/.test(sum)) fail('not a save');
  const bytes = Utilities.base64Decode(body);
  const got = Utilities.computeDigest(Utilities.DigestAlgorithm.MD5, bytes).map(b => ('0' + (b & 255).toString(16)).slice(-2)).join('');
  if (got !== sum) fail('it came broken');
  const lock = LockService.getScriptLock();
  lock.waitLock(30000);
  try {
    const name = path.replace(/\//g, '~'), to = saves(), old = [], had = to.getFilesByName(name);
    while (had.hasNext()) old.push(had.next());
    to.createFile(Utilities.newBlob(bytes, 'application/octet-stream', name)).setDescription(sum);
    old.forEach(f => f.setTrashed(true)); // stays in your bin for 30 days
  } finally { lock.releaseLock(); }
  return 'kept';
}
