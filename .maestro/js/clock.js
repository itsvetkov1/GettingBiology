// The copied text is the quiz header, "Точки 3 / 15 · 00:21".
// output.header      selector for exactly this header
// output.clockMoved  selector for the same score with another time
(function () {
  var text = String(maestro.copiedText || '').trim();
  var match = /^(.*[^\d])(\d\d:\d\d)$/.exec(text);
  if (!match) {
    throw new Error('The header does not end with a time: "' + text + '"');
  }
  var escape = function (s) { return s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'); };
  output.header = escape(text);
  output.clockMoved = escape(match[1]) + '(?!' + match[2] + ').*';
})();
