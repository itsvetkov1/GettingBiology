// Flow 10: reads one value of the OLD app's results screen from the copied text.
// output.oldKind is 'score', 'xp' or 'level'. The old screens are in English or Bulgarian.
(function () {
  var text = String(maestro.copiedText || '');
  var patterns = {
    score: /(\d+)\s*\/\s*15/,
    xp: /\+?\s*(\d+)\s*XP/i,
    level: /(?:Level|Ниво)\s*(\d+)/i
  };
  var match = patterns[output.oldKind].exec(text);
  if (!match) {
    throw new Error('Old results: no ' + output.oldKind + ' in "' + text + '"');
  }
  output['old_' + output.oldKind] = parseInt(match[1], 10);
})();
