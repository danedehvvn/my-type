pipeline {
    agent any
    options {
        timestamps()
        timeout(time: 30, unit: 'MINUTES')
        disableConcurrentBuilds()
    }
    // 약 2분마다 GitHub 에 새 커밋이 있는지 확인한다
    triggers { pollSCM('H/2 * * * *') }
    environment {
        IMAGE = 'karrsiel/heartbit-backend'
        TAG   = "${env.BUILD_NUMBER}"
    }
    stages {
        stage('Test') {
            steps {
                sh 'docker build --target build -t heartbit-test ./backend'
                // BackendApplicationTests 는 MySQL 이 필요하므로 제외한다
                sh "docker run --rm -e SPRING_CONFIG_ONNOTFOUND=ignore heartbit-test mvn -B test '-Dtest=!BackendApplicationTests'"
            }
        }
        stage('Build Image') {
            steps {
                sh 'docker build -t $IMAGE:$TAG -t $IMAGE:latest ./backend'
            }
        }
        stage('Push') {
            steps {
                withCredentials([usernamePassword(credentialsId: 'dockerhub-creds',
                        usernameVariable: 'DOCKER_USER', passwordVariable: 'DOCKER_PASS')]) {
                    sh 'echo "$DOCKER_PASS" | docker login -u "$DOCKER_USER" --password-stdin'
                    sh 'docker push $IMAGE:$TAG'
                    sh 'docker push $IMAGE:latest'
                }
            }
        }
        stage('Deploy') {
            steps {
                // DB 는 건드리지 않고 app 컨테이너만 새 이미지로 교체한다
                withCredentials([file(credentialsId: 'heartbit-env', variable: 'ENV_FILE')]) {
                    sh 'docker compose -p lionproject_team04 --env-file "$ENV_FILE" up -d --no-build --no-deps app'
                }
                sh '''
                    for i in $(seq 1 40); do
                      if docker logs lionproject_team04-app-1 2>&1 | grep -q "Started BackendApplication"; then
                        echo "배포 성공"; exit 0
                      fi
                      sleep 3
                    done
                    docker logs --tail 50 lionproject_team04-app-1
                    exit 1
                '''
            }
        }
    }
    post { always { sh 'docker logout || true' } }
}
