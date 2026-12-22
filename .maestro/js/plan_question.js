// sub/quiz.yaml: what to do with question output.n.
output.want = output.wrongAt.indexOf(output.n) >= 0 ? 'wrong' : 'right';
output.hints = output.hintAt.indexOf(output.n) >= 0 ? 1 : 0;
