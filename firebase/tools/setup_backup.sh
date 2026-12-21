#!/bin/bash
# Sets up the database backup's sign-in (docs/RELEASE_PLAN.md, Backup), run once by the owner in Google Cloud Shell
# (shell.cloud.google.com, already signed in to his Google account). It makes a robot account that may only READ the
# database ("Cloud Datastore Viewer"), and lets only this repository's backup workflow, on main, borrow it for a run
# (Workload Identity Federation: no key is made or stored anywhere). It prints the two values for GitHub. Safe to run
# again: what exists already is left as it is.
set -u
PROJECT=ngo-manager-9af98
REPO=naanumv/ngo-manager
ROBOT=ngo-backup
gcloud config set project "$PROJECT" --quiet
gcloud services enable iam.googleapis.com iamcredentials.googleapis.com sts.googleapis.com --quiet
gcloud iam service-accounts describe "$ROBOT@$PROJECT.iam.gserviceaccount.com" >/dev/null 2>&1 ||
  gcloud iam service-accounts create "$ROBOT" --display-name="NGO Manager backup (reads only)" --quiet
gcloud projects add-iam-policy-binding "$PROJECT" --member="serviceAccount:$ROBOT@$PROJECT.iam.gserviceaccount.com" \
  --role="roles/datastore.viewer" --condition=None --quiet >/dev/null
gcloud iam workload-identity-pools describe github --location=global >/dev/null 2>&1 ||
  gcloud iam workload-identity-pools create github --location=global --display-name="GitHub" --quiet
gcloud iam workload-identity-pools providers describe ngo-manager --location=global --workload-identity-pool=github >/dev/null 2>&1 ||
  gcloud iam workload-identity-pools providers create-oidc ngo-manager --location=global --workload-identity-pool=github \
    --issuer-uri="https://token.actions.githubusercontent.com" \
    --attribute-mapping="google.subject=assertion.sub,attribute.repository=assertion.repository,attribute.ref=assertion.ref" \
    --attribute-condition="assertion.repository=='$REPO' && assertion.ref=='refs/heads/main'" --quiet
NUMBER=$(gcloud projects describe "$PROJECT" --format='value(projectNumber)')
gcloud iam service-accounts add-iam-policy-binding "$ROBOT@$PROJECT.iam.gserviceaccount.com" --role="roles/iam.workloadIdentityUser" \
  --member="principalSet://iam.googleapis.com/projects/$NUMBER/locations/global/workloadIdentityPools/github/attribute.repository/$REPO" --quiet >/dev/null
echo
echo "DONE. Put these two in GitHub, Settings, Secrets and variables, Actions, Variables:"
echo "GCP_WORKLOAD_PROVIDER = projects/$NUMBER/locations/global/workloadIdentityPools/github/providers/ngo-manager"
echo "GCP_BACKUP_ACCOUNT = $ROBOT@$PROJECT.iam.gserviceaccount.com"
