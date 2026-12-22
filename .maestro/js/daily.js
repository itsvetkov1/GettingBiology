// The copied text is the name of today's challenge on Home; its name tells the database.
(function () {
  var text = String(maestro.copiedText || '');
  if (/9\./.test(text)) {
    output.db = 'class9.db';
    output.choice = '9\\. клас';
  } else if (/10\./.test(text)) {
    output.db = 'class10.db';
    output.choice = '10\\. клас';
  } else if (/Кандидатстудентско/.test(text)) {
    output.db = 'db_entrance_exam.db';
    output.choice = 'Кандидатстудентски изпит';
  } else {
    throw new Error('Unknown daily challenge: "' + text + '"');
  }
})();
