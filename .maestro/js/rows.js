// sub/read_rows.yaml: texts read from the screen in order (top to bottom, then left to right). MODE from env:
//   start  forget what was read
//   add    keep the copied text
//   check  compare with output.rowsExpected, a list of regexes that must match in full, in this order;
//          with output.rowsTail only the last ones are compared (numbers above them do not matter)
(function () {
  if (MODE === 'start') {
    output.rows = [];
    output.rowAt = 0;
    output.rowMore = true;
    return;
  }
  if (MODE === 'add') {
    output.rows = output.rows.concat([String(maestro.copiedText || '').trim()]);
    output.rowMore = true;
    return;
  }
  var expected = output.rowsExpected;
  var got = output.rowsTail ? output.rows.slice(-expected.length) : output.rows;
  var same = got.length === expected.length && expected.every(function (pattern, i) {
    return new RegExp('^(?:' + pattern + ')$').test(got[i]);
  });
  if (!same) {
    throw new Error('Rows: expected ' + expected.join(' | ') + ' but the screen gives ' + output.rows.join(' | '));
  }
})();
