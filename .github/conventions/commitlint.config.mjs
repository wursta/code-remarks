export default {
    extends: ['@commitlint/config-conventional'],
    defaultIgnores: false,
    rules: {
        'type-enum': [2, 'always', [
            'feat', 'fix', 'docs', 'style', 'refactor',
            'perf', 'test', 'build', 'ci', 'chore',
        ]],
        'subject-case': [0],
        'subject-full-stop': [0],
        'header-max-length': [0],
        'body-max-line-length': [0],
        'footer-max-line-length': [0],
    },
};
