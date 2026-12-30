def log = new File(basedir, 'build.log')
assert log.exists() : "Build log does not exist: $log"
assert log.getText('UTF-8').contains('Unsupported listMergeStrategy: BOGUS') : 'Missing expected option error in build log'
assert !new File(basedir, 'target/final.yaml').exists() : 'Output file should not be created'
