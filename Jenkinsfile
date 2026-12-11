// TeamPulse – Jenkins-Pipeline als Code (O-01: Jenkins-Instanz, Registry und Zielumgebung noch offen).
// Voraussetzungen am Agent: Docker (für Build-Container und Testcontainers). Keine weitere Infrastruktur nötig.
// Push und Deployment sind vorbereitet und bleiben inaktiv, solange REGISTRY bzw. DEPLOY_TARGET nicht gesetzt sind.
pipeline {
  agent { label 'docker' }

  options {
    timestamps()
    disableConcurrentBuilds()
    buildDiscarder(logRotator(numToKeepStr: '30'))
    timeout(time: 60, unit: 'MINUTES')
  }

  parameters {
    booleanParam(name: 'RUN_E2E', defaultValue: false, description: 'End-to-End-Tests gegen eine temporäre Compose-Umgebung ausführen')
  }

  environment {
    // E-24: Registry noch nicht festgelegt – in der Jenkins-Konfiguration setzen (z. B. registry.example.invalid/teampulse)
    REGISTRY = "${env.TP_REGISTRY ?: ''}"
    IMAGE_TAG = "${env.GIT_COMMIT ? env.GIT_COMMIT.take(12) : 'local'}"
  }

  stages {
    stage('Backend: Build und Tests') {
      agent {
        docker {
          image 'maven:3.9-eclipse-temurin-21'
          args '-v /var/run/docker.sock:/var/run/docker.sock -v teampulse-m2:/root/.m2 --group-add 0 -e TESTCONTAINERS_RYUK_DISABLED=true'
          reuseNode true
        }
      }
      steps {
        dir('backend') {
          sh 'mvn -B verify'
        }
      }
      post {
        always {
          junit allowEmptyResults: false, testResults: 'backend/target/surefire-reports/*.xml, backend/target/failsafe-reports/*.xml'
        }
      }
    }

    stage('Frontend: Typprüfung, Tests, Build') {
      agent {
        docker {
          image 'node:24-alpine'
          reuseNode true
        }
      }
      steps {
        dir('frontend') {
          sh 'npm ci --no-audit --no-fund'
          sh 'npm run typecheck'
          sh 'npm test'
          sh 'npm run build'
        }
      }
    }

    stage('Secret-Scan') {
      agent {
        docker {
          image 'zricethezav/gitleaks:latest'
          args '--entrypoint='
          reuseNode true
        }
      }
      steps {
        sh 'gitleaks detect --source . --no-banner --redact'
      }
    }

    stage('Container-Images') {
      steps {
        sh 'docker build -t teampulse-backend:$IMAGE_TAG backend'
        sh 'docker build -t teampulse-web:$IMAGE_TAG frontend'
      }
    }

    stage('End-to-End (optional)') {
      when { expression { return params.RUN_E2E } }
      steps {
        sh '''
          bash tools/setup-env.sh
          docker compose -p teampulse-ci up -d --build
          bash tools/e2e.sh
        '''
      }
      post {
        always {
          sh 'docker compose -p teampulse-ci down -v || true'
        }
      }
    }

    stage('Push (vorbereitet)') {
      when { allOf { branch 'main'; expression { return env.REGISTRY?.trim() } } }
      steps {
        withCredentials([usernamePassword(credentialsId: 'teampulse-registry', usernameVariable: 'REG_USER', passwordVariable: 'REG_PASS')]) {
          sh '''
            echo "$REG_PASS" | docker login "${REGISTRY%%/*}" -u "$REG_USER" --password-stdin
            for img in backend web; do
              docker tag teampulse-$img:$IMAGE_TAG $REGISTRY/teampulse-$img:$IMAGE_TAG
              docker push $REGISTRY/teampulse-$img:$IMAGE_TAG
            done
          '''
        }
      }
    }

    stage('Deploy Test (vorbereitet)') {
      when { allOf { branch 'main'; expression { return env.DEPLOY_TARGET?.trim() } } }
      steps {
        echo 'Zielumgebung (E-23) noch offen – Deployment-Schritt wird nach Entscheid ergänzt.'
      }
    }

    stage('Freigabe Produktion (vorbereitet)') {
      when { allOf { branch 'main'; expression { return env.DEPLOY_TARGET?.trim() } } }
      steps {
        input message: 'Produktion deployen? (Nur nach Freigabe O-02/O-03)', submitter: 'release-managers'
      }
    }
  }

  post {
    always {
      archiveArtifacts allowEmptyArchive: true, artifacts: 'frontend/dist/**, tools/e2e/test-results/**'
    }
  }
}
